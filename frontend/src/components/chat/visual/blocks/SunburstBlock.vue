<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { hierarchy, partition, type HierarchyRectangularNode } from "d3-hierarchy";
import { select } from "d3-selection";
import { arc } from "d3-shape";
import { useI18n } from "vue-i18n";
import type { VisualHierarchyItem, VisualSunburstNode } from "@/lib/visuals/types";
import { visualFamilyPalette, visualPaletteStyle } from "@/lib/visuals/palette";

const props = defineProps<{
    node: VisualSunburstNode;
}>();

const { locale } = useI18n();
const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(700);
const chartHeight = 390;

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
    renderSunburst(container, props.node, width.value, locale.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderSunburst(
    container: HTMLElement,
    node: VisualSunburstNode,
    chartWidth: number,
    currentLocale: string,
): void {
    const root = hierarchy<VisualHierarchyItem>(node.root)
        .sum((item) => (item.children ? 0 : Math.max(0, item.value ?? 0)))
        .sort((left, right) => (right.value ?? 0) - (left.value ?? 0));
    if (!root.value || root.value <= 0) {
        renderFallback(container, node, currentLocale);
        return;
    }
    const radius = Math.max(110, Math.min(chartWidth / 2, chartHeight / 2) - 20);
    const layout = partition<VisualHierarchyItem>().size([Math.PI * 2, radius]);
    const layoutRoot = layout(root as HierarchyRectangularNode<VisualHierarchyItem>);
    const descendants = layoutRoot.descendants().filter((item) => item.depth > 0);
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${chartHeight}`)
        .attr("width", chartWidth)
        .attr("height", chartHeight)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Sunburst diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const chart = svg.append("g").attr("transform", `translate(${chartWidth / 2},${chartHeight / 2})`);
    const arcGenerator = arc<HierarchyRectangularNode<VisualHierarchyItem>>()
        .startAngle((item) => item.x0 - Math.PI / 2)
        .endAngle((item) => item.x1 - Math.PI / 2)
        .innerRadius((item) => Math.max(0, item.y0 + 2))
        .outerRadius((item) => Math.max(0, item.y1 - 2));
    const paths = chart
        .append("g")
        .selectAll<SVGPathElement, HierarchyRectangularNode<VisualHierarchyItem>>("path")
        .data(descendants)
        .join("path")
        .attr("d", (item) => arcGenerator(item) ?? "")
        .attr("class", (item) => {
            const palette = hierarchyPalette(item);
            return `${palette.fill} ${palette.stroke} cursor-pointer transition-opacity motion-reduce:transition-none`;
        })
        .attr("style", (item) => visualPaletteStyle(hierarchyPalette(item)))
        .attr("stroke-width", 1)
        .attr("role", "graphics-symbol")
        .attr("aria-label", (item) => itemReadout(item, currentLocale));
    paths.append("title").text((item) => itemReadout(item, currentLocale));
    const labels = chart
        .append("g")
        .selectAll<SVGTextElement, HierarchyRectangularNode<VisualHierarchyItem>>("text")
        .data(descendants.filter((item) => labelVisible(item)))
        .join("text")
        .attr("transform", (item) => labelTransform(item))
        .attr("text-anchor", (item) => labelAnchor(item))
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => item.data.label);
    chart
        .append("text")
        .attr("text-anchor", "middle")
        .attr("y", -5)
        .attr("font-family", "inherit")
        .attr("font-size", 13)
        .attr("font-weight", 600)
        .attr("class", "pointer-events-none fill-foreground")
        .text(node.root.label);
    chart
        .append("text")
        .attr("text-anchor", "middle")
        .attr("y", 15)
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "pointer-events-none fill-muted-foreground tabular-nums")
        .text(formatValue(layoutRoot.value ?? 0, currentLocale));

    paths.on("pointerenter", (_event, item) => activate(item)).on("pointerleave", clear);

    function activate(item: HierarchyRectangularNode<VisualHierarchyItem>): void {
        const related = new Set(item.ancestors().concat(item.descendants()));
        paths.classed("opacity-20", (candidate) => !related.has(candidate));
        labels.classed("opacity-25", (candidate) => !related.has(candidate));
        paths.attr("stroke-width", (candidate) => (candidate === item ? 2 : 1));
    }

    function clear(): void {
        paths.classed("opacity-20", false);
        labels.classed("opacity-25", false);
        paths.attr("stroke-width", 1);
    }

    function labelVisible(item: HierarchyRectangularNode<VisualHierarchyItem>): boolean {
        return item.x1 - item.x0 > 0.2 && item.y1 - item.y0 > 24;
    }

    function labelTransform(item: HierarchyRectangularNode<VisualHierarchyItem>): string {
        const angle = (((item.x0 + item.x1) / 2 - Math.PI / 2) * 180) / Math.PI;
        const radius = (item.y0 + item.y1) / 2;
        const flip = angle > 90 || angle < -90;
        return `rotate(${angle}) translate(${radius},0) rotate(${flip ? 180 : 0})`;
    }

    function labelAnchor(item: HierarchyRectangularNode<VisualHierarchyItem>): "start" | "end" {
        const angle = (((item.x0 + item.x1) / 2 - Math.PI / 2) * 180) / Math.PI;
        return angle > 90 || angle < -90 ? "end" : "start";
    }
}

function hierarchyPalette(item: HierarchyRectangularNode<VisualHierarchyItem>) {
    let branch = item;
    while (branch.parent && branch.parent.depth > 0) {
        branch = branch.parent;
    }
    const family = branch.parent?.children?.indexOf(branch) ?? 0;
    const siblingIndex = item.parent?.depth === 0 ? 0 : (item.parent?.children?.indexOf(item) ?? 0);
    return visualFamilyPalette(item.data.tone, family, Math.max(0, item.depth - 1) + siblingIndex);
}

function itemReadout(item: HierarchyRectangularNode<VisualHierarchyItem>, currentLocale: string): string {
    return `${item.data.label}: ${formatValue(item.value ?? 0, currentLocale)}`;
}

function renderFallback(container: HTMLElement, node: VisualSunburstNode, currentLocale: string): void {
    const items = hierarchy(node.root).descendants().slice(1);
    select(container)
        .append("ul")
        .attr("data-visual-sunburst-fallback", "true")
        .attr("class", "grid gap-1.5 text-sm text-foreground")
        .selectAll("li")
        .data(items)
        .join("li")
        .attr("class", "flex items-baseline justify-between gap-4 border-b border-border/60 pb-1.5 last:border-b-0")
        .each(function (item) {
            const row = select(this);
            row.append("span").attr("class", "truncate").text(item.data.label);
            row.append("span")
                .attr("class", "shrink-0 tabular-nums text-muted-foreground")
                .text(formatValue(item.value ?? 0, currentLocale));
        });
}

function formatValue(value: number, currentLocale: string): string {
    return new Intl.NumberFormat(currentLocale, { maximumFractionDigits: 1 }).format(value);
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0" />
  </section>
</template>
