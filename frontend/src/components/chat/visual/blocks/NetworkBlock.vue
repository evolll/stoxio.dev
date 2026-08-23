<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { select } from "d3-selection";
import { useI18n } from "vue-i18n";
import type { VisualNetworkEdge, VisualNetworkNode } from "@/lib/visuals/types";
import { visualFamilyPalette, visualPaletteStyle } from "@/lib/visuals/palette";
import {
    createNetworkLayout,
    networkEdgeLabelPosition,
    networkEdgePath,
    visibleNetworkEdgeLabels,
    type NetworkLayoutEdge,
    type NetworkLayoutNode,
} from "@/lib/visuals/geometry/networkLayout";

const props = defineProps<{
    node: VisualNetworkNode;
}>();

const { locale } = useI18n();
const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(700);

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
    renderNetwork(container, props.node, width.value, locale.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderNetwork(
    container: HTMLElement,
    node: VisualNetworkNode,
    chartWidth: number,
    currentLocale: string,
): void {
    const layout = createNetworkLayout(node, chartWidth);
    const maximumEdgeValue = Math.max(...layout.edges.map((item) => item.edge.value ?? 0), 1);
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${layout.width} ${layout.height}`)
        .attr("width", layout.width)
        .attr("height", layout.height)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Network diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const edgeSelection = svg
        .append("g")
        .selectAll<SVGPathElement, NetworkLayoutEdge>("path")
        .data(layout.edges)
        .join("path")
        .attr("d", (item) => networkEdgePath(item))
        .attr("fill", "none")
        .attr("stroke-width", (item) => edgeStrokeWidth(item, maximumEdgeValue))
        .attr("stroke-linecap", "round")
        .attr(
            "class",
            (item) =>
                `${visualFamilyPalette(item.edge.tone, item.family, item.variant).edge} opacity-55 transition-opacity motion-reduce:transition-none`,
        )
        .attr("style", (item) => visualPaletteStyle(visualFamilyPalette(item.edge.tone, item.family, item.variant)))
        .attr("pointer-events", "stroke");
    edgeSelection.append("title").text((item) => edgeReadout(item.edge, currentLocale));
    const edgeHitSelection = svg
        .append("g")
        .selectAll<SVGPathElement, NetworkLayoutEdge>("path")
        .data(layout.edges)
        .join("path")
        .attr("d", (item) => networkEdgePath(item))
        .attr("fill", "none")
        .attr("stroke", "transparent")
        .attr("stroke-width", 14)
        .attr("pointer-events", "stroke")
        .attr("class", "cursor-pointer");
    const edgeLabels = svg
        .append("g")
        .selectAll<SVGTextElement, NetworkLayoutEdge>("text")
        .data(visibleNetworkEdgeLabels(layout))
        .join("text")
        .attr("x", (item) => networkEdgeLabelPosition(item).x)
        .attr("y", (item) => networkEdgeLabelPosition(item).y)
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground")
        .attr("paint-order", "stroke")
        .attr("stroke", "var(--background)")
        .attr("stroke-width", 4)
        .attr("stroke-linejoin", "round")
        .text((item) => item.edge.label ?? "");

    const nodeSelection = svg
        .append("g")
        .selectAll<SVGGElement, NetworkLayoutNode>("g")
        .data(layout.nodes)
        .join("g")
        .attr("transform", (item) => `translate(${item.x ?? 0},${item.y ?? 0})`)
        .attr("role", "graphics-symbol")
        .attr("aria-label", (item) => nodeReadout(item))
        .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none");
    const nodeRects = nodeSelection
        .append("rect")
        .attr("x", (item) => -item.width / 2)
        .attr("y", (item) => -item.height / 2)
        .attr("width", (item) => item.width)
        .attr("height", (item) => item.height)
        .attr("rx", 6)
        .attr("stroke-width", 1.2)
        .attr("class", (item) => {
            const palette = visualFamilyPalette(item.tone, item.family, item.variant);
            return `${palette.surface} ${palette.stroke} transition-colors motion-reduce:transition-none`;
        })
        .attr("style", (item) => visualPaletteStyle(visualFamilyPalette(item.tone, item.family, item.variant)));
    nodeSelection
        .append("circle")
        .attr("cx", (item) => -item.width / 2 + 14)
        .attr("cy", (item) => (item.displayDetail ? -8 : 0))
        .attr("r", (item) => Math.min(6, 4 + item.degree * 0.25))
        .attr("class", (item) => visualFamilyPalette(item.tone, item.family, item.variant).fill)
        .attr("style", (item) => visualPaletteStyle(visualFamilyPalette(item.tone, item.family, item.variant)));
    nodeSelection.append("title").text((item) => nodeReadout(item));
    nodeSelection
        .append("text")
        .attr("x", (item) => -item.width / 2 + 25)
        .attr("y", (item) => (item.displayDetail ? -5 : 4))
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => item.displayLabel);
    nodeSelection
        .filter((item) => Boolean(item.displayDetail))
        .append("text")
        .attr("x", (item) => -item.width / 2 + 25)
        .attr("y", 13)
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground")
        .text((item) => item.displayDetail ?? "");

    nodeSelection.on("pointerenter", (_event, item) => activateNode(item)).on("pointerleave", clear);
    edgeHitSelection.on("pointerenter", (_event, item) => activateEdge(item)).on("pointerleave", clear);

    function activateNode(item: NetworkLayoutNode): void {
        const related = new Set<string>([item.id]);
        for (const edge of layout.edges) {
            if (edge.edge.from === item.id || edge.edge.to === item.id) {
                related.add(edge.edge.from);
                related.add(edge.edge.to);
            }
        }
        nodeSelection.classed("opacity-20", (candidate) => !related.has(candidate.id));
        edgeSelection.classed("opacity-15", (edge) => edge.edge.from !== item.id && edge.edge.to !== item.id);
        edgeLabels.classed("opacity-20", (edge) => edge.edge.from !== item.id && edge.edge.to !== item.id);
        nodeRects.attr("stroke-width", (candidate) => (candidate.id === item.id ? 2.3 : 1.2));
    }

    function activateEdge(item: NetworkLayoutEdge): void {
        const related = new Set([item.edge.from, item.edge.to]);
        nodeSelection.classed("opacity-20", (candidate) => !related.has(candidate.id));
        edgeSelection.classed("opacity-15", (candidate) => candidate !== item);
        edgeLabels.classed("opacity-20", (candidate) => candidate !== item);
        nodeRects.attr("stroke-width", (candidate) => (related.has(candidate.id) ? 2.3 : 1.2));
    }

    function clear(): void {
        nodeSelection.classed("opacity-20", false);
        edgeSelection.classed("opacity-15", false);
        edgeLabels.classed("opacity-20", false);
        nodeRects.attr("stroke-width", 1.2);
    }
}

function edgeStrokeWidth(edge: NetworkLayoutEdge, maximumValue: number): number {
    if (edge.edge.value === undefined) {
        return 1.5;
    }
    return 1.6 + Math.sqrt(edge.edge.value / maximumValue) * 2.8;
}

function nodeReadout(item: NetworkLayoutNode): string {
    const detail = item.detail ? `: ${item.detail}` : "";
    return `${item.label}${detail}`;
}

function edgeReadout(item: VisualNetworkEdge, currentLocale: string): string {
    const label = item.label ? `, ${item.label}` : "";
    const value = item.value === undefined ? "" : `: ${formatValue(item.value, currentLocale)}`;
    return `${item.from} -> ${item.to}${value}${label}`;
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
