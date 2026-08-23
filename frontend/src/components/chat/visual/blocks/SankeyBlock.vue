<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { sankey, sankeyLinkHorizontal, type SankeyGraph, type SankeyLink, type SankeyNode } from "d3-sankey";
import { select } from "d3-selection";
import { useI18n } from "vue-i18n";
import type { VisualSankeyNode, VisualSankeyNodeItem, VisualTone } from "@/lib/visuals/types";
import { visualFamilyPalette, visualPaletteStyle } from "@/lib/visuals/palette";
import { directedColorFamilies } from "@/lib/visuals/colorFamilies";
import { truncateLabel } from "@/lib/visuals/geometry/shared";

const props = defineProps<{
    node: VisualSankeyNode;
}>();

interface LayoutNode extends VisualSankeyNodeItem {
    id: string;
    family: number;
    variant: number;
}

interface LayoutLink {
    source: string | LayoutNode;
    target: string | LayoutNode;
    value: number;
    label?: string;
    tone: VisualTone;
    family: number;
    variant: number;
}

type SankeyLayoutNode = SankeyNode<LayoutNode, LayoutLink>;
type SankeyLayoutLink = SankeyLink<LayoutNode, LayoutLink>;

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
    renderSankey(container, props.node, width.value, locale.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderSankey(container: HTMLElement, node: VisualSankeyNode, chartWidth: number, currentLocale: string): void {
    const colorFamilies = directedColorFamilies(node.nodes, node.edges);
    const chartHeight = sankeyChartHeight(node, colorFamilies.depthByNode);
    const labelSpace = chartWidth < 560 ? 104 : 138;
    const layout = sankey<{ nodes: LayoutNode[]; links: LayoutLink[] }, LayoutNode, LayoutLink>()
        .nodeId((item) => item.id)
        .nodeWidth(14)
        .nodePadding(16)
        .nodeSort(null)
        .linkSort(null)
        .extent([
            [labelSpace, 24],
            [Math.max(labelSpace + 120, chartWidth - labelSpace), chartHeight - 24],
        ]);
    let graph: SankeyGraph<LayoutNode, LayoutLink>;
    try {
        graph = layout({
            nodes: node.nodes.map((item) => ({
                ...item,
                id: item.label,
                family: colorFamilies.familyByNode.get(item.label) ?? 0,
                variant: colorFamilies.variantByNode.get(item.label) ?? 0,
            })),
            links: node.edges.map((item, index) => ({
                source: item.from,
                target: item.to,
                value: item.value,
                ...(item.label ? { label: item.label } : {}),
                tone: item.tone,
                family: colorFamilies.familyByEdge[index] ?? 0,
                variant: colorFamilies.variantByEdge[index] ?? 0,
            })),
        });
    } catch {
        renderSankeyFallback(container, node, currentLocale);
        return;
    }

    const root = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${chartHeight}`)
        .attr("width", chartWidth)
        .attr("height", chartHeight)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Sankey diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const linkGenerator = sankeyLinkHorizontal<LayoutNode, LayoutLink>();
    const linkSelection = root
        .append("g")
        .attr("fill", "none")
        .selectAll<SVGPathElement, SankeyLayoutLink>("path")
        .data(graph.links)
        .join("path")
        .attr("d", (item) => linkGenerator(item) ?? "")
        .attr("stroke-width", (item) => Math.max(1, item.width ?? 1))
        .attr("stroke-linecap", "butt")
        .attr(
            "class",
            (item) =>
                `${visualFamilyPalette(item.tone, item.family, item.variant).edge} opacity-40 transition-opacity motion-reduce:transition-none`,
        )
        .attr("style", (item) => visualPaletteStyle(visualFamilyPalette(item.tone, item.family, item.variant)))
        .attr("pointer-events", "stroke");
    linkSelection.append("title").text((item) => linkReadout(item, currentLocale));
    const linkHitSelection = root
        .append("g")
        .attr("fill", "none")
        .selectAll<SVGPathElement, SankeyLayoutLink>("path")
        .data(graph.links)
        .join("path")
        .attr("d", (item) => linkGenerator(item) ?? "")
        .attr("stroke", "transparent")
        .attr("stroke-width", (item) => Math.max(12, item.width ?? 12))
        .attr("pointer-events", "stroke")
        .attr("class", "cursor-pointer");

    const linkLabels = root
        .append("g")
        .selectAll<SVGTextElement, SankeyLayoutLink>("text")
        .data(graph.links.filter((item) => linkLabelVisible(item, graph.links.length)))
        .join("text")
        .attr("x", (item) => linkCenter(item).x)
        .attr("y", (item) => linkCenter(item).y)
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground tabular-nums")
        .text((item) => linkLabel(item, currentLocale));

    const nodeSelection = root
        .append("g")
        .selectAll<SVGGElement, SankeyLayoutNode>("g")
        .data(graph.nodes)
        .join("g")
        .attr("role", "graphics-symbol")
        .attr("aria-label", (item) => nodeReadout(item, currentLocale))
        .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none");
    const nodeRects = nodeSelection
        .append("rect")
        .attr("x", (item) => item.x0 ?? 0)
        .attr("y", (item) => item.y0 ?? 0)
        .attr("width", (item) => Math.max(1, (item.x1 ?? 0) - (item.x0 ?? 0)))
        .attr("height", (item) => Math.max(1, (item.y1 ?? 0) - (item.y0 ?? 0)))
        .attr("rx", 4)
        .attr("stroke-width", 1)
        .attr("class", (item) => {
            const palette = visualFamilyPalette(item.tone, item.family, item.variant);
            return `${palette.surface} ${palette.stroke} transition-colors motion-reduce:transition-none`;
        })
        .attr("style", (item) => visualPaletteStyle(visualFamilyPalette(item.tone, item.family, item.variant)));
    nodeSelection.append("title").text((item) => nodeReadout(item, currentLocale));
    nodeSelection
        .append("text")
        .attr("x", (item) => labelPosition(item, chartWidth).x)
        .attr("y", (item) => labelPosition(item, chartWidth).y - (nodeHasValueLabel(item) ? 4 : 0))
        .attr("text-anchor", (item) => labelPosition(item, chartWidth).anchor)
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => truncateLabel(item.label, chartWidth < 560 ? 14 : 20));
    nodeSelection
        .filter((item) => nodeHasValueLabel(item))
        .append("text")
        .attr("x", (item) => labelPosition(item, chartWidth).x)
        .attr("y", (item) => labelPosition(item, chartWidth).y + 16)
        .attr("text-anchor", (item) => labelPosition(item, chartWidth).anchor)
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground tabular-nums")
        .text((item) => formatValue(item.value ?? 0, currentLocale));

    nodeSelection.on("pointerenter", (_event, item) => activate(item)).on("pointerleave", clear);
    linkHitSelection.on("pointerenter", (_event, item) => activateLink(item)).on("pointerleave", clear);

    function activate(item: SankeyLayoutNode): void {
        const related = new Set<string>([item.id]);
        for (const link of graph.links) {
            if (nodeId(link.source) === item.id || nodeId(link.target) === item.id) {
                related.add(nodeId(link.source));
                related.add(nodeId(link.target));
            }
        }
        nodeSelection.classed("opacity-25", (candidate) => !related.has(candidate.id));
        linkSelection.classed(
            "opacity-15",
            (link) => !related.has(nodeId(link.source)) || !related.has(nodeId(link.target)),
        );
        linkLabels.classed(
            "opacity-25",
            (link) => !related.has(nodeId(link.source)) || !related.has(nodeId(link.target)),
        );
        nodeRects.attr("stroke-width", (candidate) => (candidate.id === item.id ? 2 : 1));
    }

    function activateLink(item: SankeyLayoutLink): void {
        const source = nodeId(item.source);
        const target = nodeId(item.target);
        const related = new Set([source, target]);
        nodeSelection.classed("opacity-25", (candidate) => !related.has(candidate.id));
        linkSelection.classed("opacity-15", (candidate) => candidate !== item);
        linkLabels.classed("opacity-25", (candidate) => candidate !== item);
        nodeRects.attr("stroke-width", (candidate) => (related.has(candidate.id) ? 2 : 1));
    }

    function clear(): void {
        nodeSelection.classed("opacity-25", false);
        linkSelection.classed("opacity-15", false);
        linkLabels.classed("opacity-25", false);
        nodeRects.attr("stroke-width", 1);
    }
}

function sankeyChartHeight(node: VisualSankeyNode, depthByNode: ReadonlyMap<string, number>): number {
    const countByDepth = new Map<number, number>();
    for (const item of node.nodes) {
        const depth = depthByNode.get(item.label) ?? 0;
        countByDepth.set(depth, (countByDepth.get(depth) ?? 0) + 1);
    }
    const maximumColumnSize = Math.max(...countByDepth.values(), 1);
    return Math.max(320, 72 + maximumColumnSize * 44);
}

function renderSankeyFallback(container: HTMLElement, node: VisualSankeyNode, currentLocale: string): void {
    const fallback = select(container)
        .append("div")
        .attr("data-visual-sankey-fallback", "true")
        .attr("class", "space-y-2 text-sm text-foreground");
    fallback
        .append("ul")
        .attr("class", "grid gap-1.5")
        .selectAll("li")
        .data(node.edges)
        .join("li")
        .attr(
            "class",
            "flex min-w-0 items-baseline justify-between gap-4 border-b border-border/60 pb-1.5 last:border-b-0",
        )
        .each(function (link) {
            const item = select(this);
            item.append("span").attr("class", "min-w-0 truncate").text(`${link.from} -> ${link.to}`);
            item.append("span")
                .attr("class", "shrink-0 tabular-nums text-muted-foreground")
                .text(formatValue(link.value, currentLocale));
        });
}

function nodeId(value: string | SankeyLayoutNode): string {
    return typeof value === "string" ? value : value.id;
}

function nodeReadout(item: SankeyLayoutNode, currentLocale: string): string {
    const detail = item.detail ? `: ${item.detail}` : "";
    return `${item.label}${detail} (${formatValue(item.value ?? 0, currentLocale)})`;
}

function linkReadout(item: SankeyLayoutLink, currentLocale: string): string {
    const source = nodeId(item.source);
    const target = nodeId(item.target);
    const label = item.label ? `, ${item.label}` : "";
    return `${source} -> ${target}: ${formatValue(item.value, currentLocale)}${label}`;
}

function linkLabel(item: SankeyLayoutLink, currentLocale: string): string {
    const value = formatValue(item.value, currentLocale);
    return item.label ? `${item.label} · ${value}` : value;
}

function linkLabelVisible(item: SankeyLayoutLink, linkCount: number): boolean {
    return linkCount <= 12 && Boolean(item.label) && (item.width ?? 0) >= 11;
}

function linkCenter(item: SankeyLayoutLink): { x: number; y: number } {
    const source = item.source as SankeyLayoutNode;
    const target = item.target as SankeyLayoutNode;
    return {
        x: ((source.x1 ?? 0) + (target.x0 ?? 0)) / 2,
        y: ((item.y0 ?? 0) + (item.y1 ?? 0)) / 2 - 4,
    };
}

function labelPosition(item: SankeyLayoutNode, chartWidth: number): { x: number; y: number; anchor: "start" | "end" } {
    const nodeX = item.x0 ?? 0;
    const nodeY = ((item.y0 ?? 0) + (item.y1 ?? 0)) / 2;
    const isRightSide = nodeX > chartWidth / 2;
    return {
        x: isRightSide ? (item.x0 ?? 0) - 8 : (item.x1 ?? 0) + 8,
        y: nodeY - 3,
        anchor: isRightSide ? "end" : "start",
    };
}

function nodeHasValueLabel(item: SankeyLayoutNode): boolean {
    return (item.y1 ?? 0) - (item.y0 ?? 0) >= 32;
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
