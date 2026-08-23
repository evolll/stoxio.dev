<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { chord, type Chord, type ChordGroup, type ChordSubgroup } from "d3-chord";
import { select } from "d3-selection";
import { arc } from "d3-shape";
import { ribbon } from "d3-chord";
import { useI18n } from "vue-i18n";
import type { VisualChordNode, VisualTone } from "@/lib/visuals/types";
import { visualFamilyPalette, visualPaletteStyle } from "@/lib/visuals/palette";

const props = defineProps<{
    node: VisualChordNode;
}>();

const { locale } = useI18n();
const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(700);
const chartHeight = 410;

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
    renderChord(container, props.node, width.value, locale.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderChord(container: HTMLElement, node: VisualChordNode, chartWidth: number, currentLocale: string): void {
    const nodeIndex = new Map(node.nodes.map((item, index) => [item.label, index]));
    const matrix = node.nodes.map(() => node.nodes.map(() => 0));
    for (const link of node.edges) {
        const source = nodeIndex.get(link.from);
        const target = nodeIndex.get(link.to);
        if (source !== undefined && target !== undefined) {
            matrix[source]![target]! += link.value;
        }
    }
    const layout = chord().padAngle(0.035);
    const chords = layout(matrix);
    const radius = Math.max(112, Math.min(chartWidth / 2, chartHeight / 2) - 30);
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${chartHeight}`)
        .attr("width", chartWidth)
        .attr("height", chartHeight)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Chord diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const chart = svg.append("g").attr("transform", `translate(${chartWidth / 2},${chartHeight / 2})`);
    const arcGenerator = arc<ChordGroup>()
        .innerRadius(radius - 18)
        .outerRadius(radius);
    const ribbonGenerator = ribbon<Chord, ChordSubgroup>().radius(radius - 22);
    const groupSelection = chart
        .append("g")
        .selectAll<SVGPathElement, ChordGroup>("path")
        .data(chords.groups)
        .join("path")
        .attr("d", (item) => arcGenerator(item) ?? "")
        .attr("class", (item) => {
            const palette = visualFamilyPalette(node.nodes[item.index]!.tone, item.index);
            return `${palette.fill} ${palette.stroke} cursor-pointer transition-opacity motion-reduce:transition-none`;
        })
        .attr("style", (item) => visualPaletteStyle(visualFamilyPalette(node.nodes[item.index]!.tone, item.index)))
        .attr("stroke-width", 1)
        .attr("role", "graphics-symbol")
        .attr("aria-label", (item) => `${node.nodes[item.index]!.label}: ${formatValue(item.value, currentLocale)}`);
    groupSelection
        .append("title")
        .text((item) => `${node.nodes[item.index]!.label}: ${formatValue(item.value, currentLocale)}`);

    const linkSelection = chart
        .append("g")
        .attr("fill", "none")
        .selectAll<SVGPathElement, Chord>("path")
        .data(chords)
        .join("path")
        .attr("d", (item) => ribbonGenerator(item) ?? "")
        .attr("class", (item) => {
            const palette = visualFamilyPalette(linkTone(item, node, nodeIndex), item.source.index, 1);
            return `${palette.fill} ${palette.stroke} opacity-55 cursor-pointer transition-opacity motion-reduce:transition-none`;
        })
        .attr("style", (item) =>
            visualPaletteStyle(visualFamilyPalette(linkTone(item, node, nodeIndex), item.source.index, 1)),
        )
        .attr("stroke-width", 0.5);
    linkSelection.append("title").text((item) => chordReadout(item, node, nodeIndex, currentLocale));

    const labels = chart
        .append("g")
        .selectAll<SVGTextElement, ChordGroup>("text")
        .data(chords.groups)
        .join("text")
        .attr("transform", (item) => groupLabelTransform(item, radius + 12))
        .attr("text-anchor", (item) => groupLabelAnchor(item))
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "pointer-events-none fill-foreground")
        .text((item) => node.nodes[item.index]!.label);
    const valueLabels = chart
        .append("g")
        .selectAll<SVGTextElement, Chord>("text")
        .data(chords.filter((item) => chordLabelVisible(item)))
        .join("text")
        .attr("transform", (item) => chordLabelTransform(item, radius - 30))
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("class", "pointer-events-none fill-muted-foreground tabular-nums")
        .text((item) => formatValue(item.source.value + item.target.value, currentLocale));

    groupSelection.on("pointerenter", (_event, item) => activateGroup(item.index)).on("pointerleave", clear);
    linkSelection.on("pointerenter", (_event, item) => activateChord(item)).on("pointerleave", clear);
    function activateGroup(index: number): void {
        groupSelection.classed("opacity-20", (item) => item.index !== index);
        linkSelection.classed("opacity-15", (item) => item.source.index !== index && item.target.index !== index);
        labels.classed("opacity-25", (item) => item.index !== index);
        valueLabels.classed("opacity-25", (item) => item.source.index !== index && item.target.index !== index);
    }

    function activateChord(item: Chord): void {
        groupSelection.classed(
            "opacity-20",
            (candidate) => candidate.index !== item.source.index && candidate.index !== item.target.index,
        );
        linkSelection.classed("opacity-15", (candidate) => candidate !== item);
        labels.classed(
            "opacity-25",
            (candidate) => candidate.index !== item.source.index && candidate.index !== item.target.index,
        );
        valueLabels.classed("opacity-25", (candidate) => candidate !== item);
    }

    function clear(): void {
        groupSelection.classed("opacity-20", false);
        linkSelection.classed("opacity-15", false);
        labels.classed("opacity-25", false);
        valueLabels.classed("opacity-25", false);
    }

    function groupLabelTransform(item: ChordGroup, labelRadius: number): string {
        const angle = (item.startAngle + item.endAngle) / 2 - Math.PI / 2;
        const degrees = (angle * 180) / Math.PI;
        return `rotate(${degrees}) translate(${labelRadius},0) rotate(${degrees > 90 || degrees < -90 ? 180 : 0})`;
    }

    function groupLabelAnchor(item: ChordGroup): "start" | "end" {
        const angle = (item.startAngle + item.endAngle) / 2 - Math.PI / 2;
        const degrees = (angle * 180) / Math.PI;
        return degrees > 90 || degrees < -90 ? "end" : "start";
    }

    function chordLabelVisible(item: Chord): boolean {
        return (
            item.source.endAngle - item.source.startAngle > 0.12 || item.target.endAngle - item.target.startAngle > 0.12
        );
    }
}

function linkTone(item: Chord, node: VisualChordNode, nodeIndex: Map<string, number>): VisualTone {
    const matching = node.edges.find((link) => {
        const sourceIndex = nodeIndex.get(link.from);
        const targetIndex = nodeIndex.get(link.to);
        return (
            (sourceIndex === item.source.index && targetIndex === item.target.index) ||
            (sourceIndex === item.target.index && targetIndex === item.source.index)
        );
    });
    return matching?.tone ?? "info";
}

function chordReadout(
    item: Chord,
    node: VisualChordNode,
    nodeIndex: Map<string, number>,
    currentLocale: string,
): string {
    const source = node.nodes[item.source.index]!.label;
    const target = node.nodes[item.target.index]!.label;
    const matching = node.edges.find((link) => {
        const sourceIndex = nodeIndex.get(link.from);
        const targetIndex = nodeIndex.get(link.to);
        return sourceIndex === item.source.index && targetIndex === item.target.index;
    });
    const label = matching?.label ? `, ${matching.label}` : "";
    return `${source} -> ${target}: ${formatValue(item.source.value + item.target.value, currentLocale)}${label}`;
}

function chordLabelTransform(item: Chord, labelRadius: number): string {
    const angle = (item.source.startAngle + item.source.endAngle) / 2 - Math.PI / 2;
    return `rotate(${(angle * 180) / Math.PI}) translate(${labelRadius},0)`;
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
