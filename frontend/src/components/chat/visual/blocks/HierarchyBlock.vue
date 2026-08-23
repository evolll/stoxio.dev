<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import {
    hierarchy,
    treemap,
    tree,
    type HierarchyNode,
    type HierarchyPointLink,
    type HierarchyPointNode,
    type HierarchyRectangularNode,
} from "d3-hierarchy";
import { linkHorizontal } from "d3-shape";
import { select } from "d3-selection";
import { useResizeObserver } from "@vueuse/core";
import type { VisualHierarchyItem, VisualHierarchyNode } from "@/lib/visuals/types";
import { visualFamilyPalette, visualPaletteStyle } from "@/lib/visuals/palette";

const props = defineProps<{
    node: VisualHierarchyNode;
}>();

const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(700);
const height = 340;

useResizeObserver(host, (entries) => {
    const nextWidth = entries[0]?.contentRect.width;
    if (nextWidth && nextWidth > 0) {
        width.value = Math.max(320, Math.round(nextWidth));
    }
});

watchEffect((onCleanup) => {
    const container = host.value;
    if (!container) {
        return;
    }
    renderHierarchy(container, props.node, width.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderHierarchy(container: HTMLElement, node: VisualHierarchyNode, chartWidth: number): void {
    const root = hierarchy<VisualHierarchyItem>(node.root);
    const leaves = root.leaves();
    const canRenderTreemap =
        leaves.length > 0 &&
        leaves.every((item) => item.data.value !== undefined && item.data.value >= 0) &&
        leaves.some((item) => (item.data.value ?? 0) > 0);
    if (canRenderTreemap) {
        renderTreemap(container, node, root as HierarchyRectangularNode<VisualHierarchyItem>, chartWidth);
        return;
    }
    const layout = tree<VisualHierarchyItem>().size([height - 36, chartWidth - 180]);
    layout(root);
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${height}`)
        .attr("width", chartWidth)
        .attr("height", height)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Hierarchy diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const linkGenerator = linkHorizontal<
        HierarchyPointLink<VisualHierarchyItem>,
        HierarchyPointNode<VisualHierarchyItem>
    >()
        .x((point) => point.y + 72)
        .y((point) => point.x + 18);
    const links = svg
        .append("g")
        .selectAll<SVGPathElement, HierarchyPointLink<VisualHierarchyItem>>("path")
        .data(root.links())
        .join("path")
        .attr("d", (link) => linkGenerator(link as HierarchyPointLink<VisualHierarchyItem>))
        .attr("fill", "none")
        .attr(
            "class",
            (link) =>
                `${hierarchyPalette(link.target).edge} opacity-55 stroke-[1.5] transition-opacity motion-reduce:transition-none`,
        )
        .attr("style", (link) => visualPaletteStyle(hierarchyPalette(link.target)));
    const nodes = svg
        .append("g")
        .selectAll<SVGGElement, HierarchyPointNode<VisualHierarchyItem>>("g")
        .data(root.descendants())
        .join("g")
        .attr("transform", (item) => `translate(${item.y},${item.x})`)
        .attr("role", "graphics-symbol")
        .attr("aria-label", (item) => (item.data.detail ? `${item.data.label}: ${item.data.detail}` : item.data.label))
        .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none");
    nodes
        .append("rect")
        .attr("x", 0)
        .attr("y", -18)
        .attr("width", 144)
        .attr("height", 36)
        .attr("rx", 6)
        .attr("class", (item) => {
            const palette = hierarchyPalette(item);
            return `${palette.surface} ${palette.stroke}`;
        })
        .attr("style", (item) => visualPaletteStyle(hierarchyPalette(item)));
    nodes
        .append("text")
        .attr("x", 10)
        .attr("y", 4)
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => item.data.label);
    nodes
        .on("pointerenter", (_event, item) => {
            const related = new Set(
                item
                    .descendants()
                    .concat(item.ancestors())
                    .map((candidate) => candidate.data.label),
            );
            nodes.classed("opacity-25", (candidate) => !related.has(candidate.data.label));
            links.classed(
                "opacity-25",
                (link) => !related.has(link.source.data.label) || !related.has(link.target.data.label),
            );
        })
        .on("pointerleave", clear);
    function clear(): void {
        nodes.classed("opacity-25", false);
        links.classed("opacity-25", false);
    }
}

function renderTreemap(
    container: HTMLElement,
    node: VisualHierarchyNode,
    root: HierarchyRectangularNode<VisualHierarchyItem>,
    chartWidth: number,
): void {
    const layout = treemap<VisualHierarchyItem>().size([chartWidth, height]).paddingInner(6);
    root.sum((item) => (item.children ? 0 : Math.max(0, item.value ?? 0)));
    layout(root);
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${height}`)
        .attr("width", chartWidth)
        .attr("height", height)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Treemap")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const cells = svg
        .append("g")
        .selectAll<SVGGElement, HierarchyRectangularNode<VisualHierarchyItem>>("g")
        .data(root.leaves())
        .join("g")
        .attr("transform", (item) => `translate(${item.x0},${item.y0})`)
        .attr("class", "cursor-pointer transition-opacity motion-reduce:transition-none");
    cells
        .append("rect")
        .attr("width", (item) => Math.max(1, item.x1 - item.x0))
        .attr("height", (item) => Math.max(1, item.y1 - item.y0))
        .attr("rx", 6)
        .attr("class", (item) => {
            const palette = hierarchyPalette(item);
            return `${palette.surface} ${palette.stroke}`;
        })
        .attr("style", (item) => visualPaletteStyle(hierarchyPalette(item)));
    cells
        .filter((item) => item.x1 - item.x0 > 62 && item.y1 - item.y0 > 28)
        .append("text")
        .attr("x", 10)
        .attr("y", 20)
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => item.data.label);
    cells
        .filter((item) => item.x1 - item.x0 > 62 && item.y1 - item.y0 > 44)
        .append("text")
        .attr("x", 10)
        .attr("y", 38)
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "pointer-events-none fill-muted-foreground tabular-nums")
        .text((item) => String(item.value ?? ""));
    cells
        .on("pointerenter", (_event, item) => {
            cells.classed("opacity-25", (candidate) => candidate !== item);
        })
        .on("pointerleave", () => {
            cells.classed("opacity-25", false);
        });
}

function hierarchyPalette(item: HierarchyNode<VisualHierarchyItem>) {
    let branch = item;
    while (branch.parent && branch.parent.depth > 0) {
        branch = branch.parent;
    }
    const family = branch.parent?.children?.indexOf(branch) ?? 0;
    const siblingIndex = item.parent?.depth === 0 ? 0 : (item.parent?.children?.indexOf(item) ?? 0);
    return visualFamilyPalette(item.data.tone, family, Math.max(0, item.depth - 1) + siblingIndex);
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0" />
  </section>
</template>
