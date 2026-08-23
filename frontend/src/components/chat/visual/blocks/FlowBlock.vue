<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import { select } from "d3-selection";
import { useResizeObserver } from "@vueuse/core";
import type { VisualFlowEdge, VisualFlowNode, VisualTone } from "@/lib/visuals/types";
import { visualFamilyPalette, visualMonotonePalette, visualPaletteStyle } from "@/lib/visuals/palette";
import { truncateLabel } from "@/lib/visuals/geometry/shared";
import {
    createFlowLayout,
    flowEdgeLabelPosition,
    flowEdgePath,
    visibleFlowEdgeLabels,
    type FlowLayoutEdge,
    type FlowLayoutNode,
} from "@/lib/visuals/geometry/flowLayout";

const props = defineProps<{
    node: VisualFlowNode;
}>();

const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(700);
let markerSequence = 0;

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
    renderFlow(container, props.node, width.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderFlow(container: HTMLElement, node: VisualFlowNode, chartWidth: number): void {
    const layout = createFlowLayout(node, chartWidth);
    const useColorFamilies = usesFlowColorFamilies(node);
    const maximumEdgeValue = Math.max(...layout.edges.map((item) => Math.abs(item.edge.value ?? 0)), 1);
    const root = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${layout.width} ${layout.height}`)
        .attr("width", layout.width)
        .attr("height", layout.height)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Flow diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto max-w-none overflow-visible");
    const markerId = `visual-flow-arrow-${markerSequence++}`;
    const marker = root
        .append("defs")
        .append("marker")
        .attr("id", markerId)
        .attr("viewBox", "0 0 8 8")
        .attr("refX", 7)
        .attr("refY", 4)
        .attr("markerWidth", 6)
        .attr("markerHeight", 6)
        .attr("orient", "auto");
    marker.append("path").attr("d", "M 0 0 L 8 4 L 0 8 z").attr("fill", "context-stroke");

    const edgeSelection = root
        .append("g")
        .selectAll<SVGGElement, FlowLayoutEdge>("g")
        .data(layout.edges)
        .join("g")
        .attr("aria-hidden", "true")
        .attr("class", "transition-opacity motion-reduce:transition-none");
    const edgePaths = edgeSelection
        .append("path")
        .attr("d", (item) => flowEdgePath(item))
        .attr("fill", "none")
        .attr("marker-end", `url(#${markerId})`)
        .attr("stroke-width", (item) => edgeStrokeWidth(item, maximumEdgeValue))
        .attr("stroke-linecap", "round")
        .attr(
            "class",
            (item) =>
                `${flowPalette(item.edge.tone, item.family, item.variant, useColorFamilies).edge} opacity-70 transition-colors motion-reduce:transition-none`,
        )
        .attr("style", (item) =>
            visualPaletteStyle(flowPalette(item.edge.tone, item.family, item.variant, useColorFamilies)),
        )
        .attr("pointer-events", "stroke");
    edgePaths.append("title").text((item) => edgeReadout(item.edge));

    const edgeLabels = root
        .append("g")
        .selectAll<SVGTextElement, FlowLayoutEdge>("text")
        .data(visibleFlowEdgeLabels(layout))
        .join("text")
        .attr("x", (item) => flowEdgeLabelPosition(item).x)
        .attr("y", (item) => flowEdgeLabelPosition(item).y)
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground")
        .attr("paint-order", "stroke")
        .attr("stroke", "var(--background)")
        .attr("stroke-width", 4)
        .attr("stroke-linejoin", "round")
        .text((item) => truncateLabel(item.edge.label ?? "", 18));

    const edgeHitPaths = root
        .append("g")
        .selectAll<SVGPathElement, FlowLayoutEdge>("path")
        .data(layout.edges)
        .join("path")
        .attr("d", (item) => flowEdgePath(item))
        .attr("fill", "none")
        .attr("stroke", "transparent")
        .attr("stroke-width", 14)
        .attr("pointer-events", "stroke")
        .attr("class", "cursor-pointer");

    const nodeSelection = root
        .append("g")
        .selectAll<SVGGElement, FlowLayoutNode>("g")
        .data(layout.nodes)
        .join("g")
        .attr("transform", (item) => `translate(${item.x},${item.y})`)
        .attr("role", "graphics-symbol")
        .attr("aria-label", (item) => (item.item.detail ? `${item.item.label}: ${item.item.detail}` : item.item.label))
        .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none");
    const nodeRects = nodeSelection
        .append("rect")
        .attr("width", (item) => item.width)
        .attr("height", (item) => item.height)
        .attr("rx", 6)
        .attr("stroke-width", 1)
        .attr("class", (item) => {
            const palette = flowPalette(item.item.tone, item.family, item.variant, useColorFamilies);
            return `${palette.surface} ${palette.stroke} transition-colors motion-reduce:transition-none`;
        })
        .attr("style", (item) =>
            visualPaletteStyle(flowPalette(item.item.tone, item.family, item.variant, useColorFamilies)),
        );
    nodeSelection
        .append("rect")
        .attr("width", 5)
        .attr("height", (item) => item.height)
        .attr("rx", 3)
        .attr("class", (item) => flowPalette(item.item.tone, item.family, item.variant, useColorFamilies).fill)
        .attr("style", (item) =>
            visualPaletteStyle(flowPalette(item.item.tone, item.family, item.variant, useColorFamilies)),
        );
    nodeSelection
        .append("title")
        .text((item) => (item.item.detail ? `${item.item.label}: ${item.item.detail}` : item.item.label));
    nodeSelection
        .append("text")
        .attr("x", 16)
        .attr("y", (item) => (item.item.detail ? 23 : item.height / 2 + 4))
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => truncateLabel(item.item.label, item.width < 160 ? 15 : 18));
    nodeSelection
        .filter((item) => Boolean(item.item.detail))
        .append("text")
        .attr("x", 16)
        .attr("y", 43)
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground")
        .text((item) => truncateLabel(item.item.detail ?? "", item.width < 160 ? 18 : 23));

    nodeSelection.on("pointerenter", (_event, item) => activateNode(item)).on("pointerleave", clear);
    edgeHitPaths.on("pointerenter", (_event, item) => activateEdge(item)).on("pointerleave", clear);

    function activateNode(item: FlowLayoutNode): void {
        const related = new Set<string>([item.item.label]);
        for (const edge of layout.edges) {
            if (edge.edge.from === item.item.label || edge.edge.to === item.item.label) {
                related.add(edge.edge.from);
                related.add(edge.edge.to);
            }
        }
        nodeSelection.classed("opacity-25", (candidate) => !related.has(candidate.item.label));
        edgeSelection.classed(
            "opacity-20",
            (edge) => edge.edge.from !== item.item.label && edge.edge.to !== item.item.label,
        );
        edgeLabels.classed(
            "opacity-20",
            (edge) => edge.edge.from !== item.item.label && edge.edge.to !== item.item.label,
        );
        nodeRects.attr("stroke-width", (candidate) => (candidate.item.label === item.item.label ? 2 : 1));
        edgePaths.attr("stroke-width", (edge) =>
            edge.edge.from === item.item.label || edge.edge.to === item.item.label
                ? edgeStrokeWidth(edge, maximumEdgeValue) + 1
                : edgeStrokeWidth(edge, maximumEdgeValue),
        );
    }

    function activateEdge(item: FlowLayoutEdge): void {
        const related = new Set([item.edge.from, item.edge.to]);
        nodeSelection.classed("opacity-25", (candidate) => !related.has(candidate.item.label));
        edgeSelection.classed("opacity-20", (edge) => edge !== item);
        edgeLabels.classed("opacity-20", (edge) => edge !== item);
        nodeRects.attr("stroke-width", (candidate) => (related.has(candidate.item.label) ? 2 : 1));
        edgePaths.attr("stroke-width", (edge) =>
            edge === item ? edgeStrokeWidth(edge, maximumEdgeValue) + 1.2 : edgeStrokeWidth(edge, maximumEdgeValue),
        );
    }

    function clear(): void {
        nodeSelection.classed("opacity-25", false);
        edgeSelection.classed("opacity-20", false);
        edgeLabels.classed("opacity-20", false);
        nodeRects.attr("stroke-width", 1);
        edgePaths.attr("stroke-width", (edge) => edgeStrokeWidth(edge, maximumEdgeValue));
    }
}

function edgeStrokeWidth(edge: FlowLayoutEdge, maximumValue: number): number {
    if (edge.edge.value === undefined) {
        return 1.5;
    }
    return 1.6 + Math.sqrt(Math.abs(edge.edge.value) / maximumValue) * 2.4;
}

function usesFlowColorFamilies(node: VisualFlowNode): boolean {
    if (node.nodes.some((item) => item.tone !== "neutral") || node.edges.some((item) => item.tone !== "neutral")) {
        return true;
    }
    const incomingCount = new Map(node.nodes.map((item) => [item.label, 0]));
    for (const edge of node.edges) {
        incomingCount.set(edge.to, (incomingCount.get(edge.to) ?? 0) + 1);
    }
    return node.nodes.filter((item) => (incomingCount.get(item.label) ?? 0) === 0).length > 1;
}

function flowPalette(tone: VisualTone, family: number, variant: number, useColorFamilies: boolean) {
    if (tone === "neutral" && !useColorFamilies) {
        return visualMonotonePalette();
    }
    return visualFamilyPalette(tone, family, variant);
}

function edgeReadout(edge: VisualFlowEdge): string {
    const label = edge.label ? `, ${edge.label}` : "";
    const value = edge.value === undefined ? "" : `: ${edge.value}`;
    return `${edge.from} -> ${edge.to}${value}${label}`;
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0 overflow-x-auto" />
  </section>
</template>
