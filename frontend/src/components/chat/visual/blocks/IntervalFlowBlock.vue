<script setup lang="ts">
import { select } from "d3-selection";
import { axisTop } from "d3-axis";
import { scaleBand, scaleLinear, scaleTime } from "d3-scale";
import { useResizeObserver } from "@vueuse/core";
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import type { VisualDataValue, VisualIntervalFlowNode } from "@/lib/visuals/types";
import { visualFamilyPalette, visualPaletteStyle } from "@/lib/visuals/palette";
import { truncateLabel } from "@/lib/visuals/geometry/shared";

const props = defineProps<{
    node: VisualIntervalFlowNode;
}>();

const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(760);
let markerSequence = 0;

useResizeObserver(host, (entries) => {
    const nextWidth = entries[0]?.contentRect.width;
    if (nextWidth && nextWidth > 0) {
        width.value = Math.max(560, Math.round(nextWidth));
    }
});

watchEffect((onCleanup) => {
    const container = host.value;
    if (!container) {
        return;
    }
    renderIntervalFlow(container, props.node, width.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderIntervalFlow(container: HTMLElement, node: VisualIntervalFlowNode, chartWidth: number): void {
    const nodes = node.items;
    if (nodes.length === 0) {
        return;
    }
    const colorFamilies = intervalColorFamilies(nodes);
    const minimum = Math.min(...nodes.map((item) => dimensionNumber(item.start, node.dimension.kind)));
    const maximum = Math.max(...nodes.map((item) => dimensionNumber(item.end, node.dimension.kind)));
    const labelWidth = chartWidth < 720 ? 132 : 168;
    const endpointWidth = chartWidth < 720 ? 156 : 190;
    const plotLeft = labelWidth;
    const plotRight = Math.max(plotLeft + 260, chartWidth - endpointWidth - 24);
    const rowHeight = 34;
    const groupGap = 18;
    const groups = Array.from(new Set(nodes.map((item) => item.group ?? "")));
    const rows = nodes.map((item) => ({ item, group: item.group ?? "" }));
    const rowHeightWithGroups = rows.length * rowHeight + groups.filter(Boolean).length * groupGap + 54;
    const xScale =
        node.dimension.kind === "temporal"
            ? scaleTime([new Date(minimum), new Date(maximum)], [plotLeft, plotRight]).nice()
            : scaleLinear([minimum, maximum], [plotLeft, plotRight]).nice();
    const positionFor = (value: VisualDataValue): number =>
        xScale(
            node.dimension.kind === "temporal"
                ? (new Date(dimensionNumber(value, node.dimension.kind)) as never)
                : (dimensionNumber(value, node.dimension.kind) as never),
        );
    const yScale = scaleBand(
        rows.map((_row, index) => String(index)),
        [48, rowHeightWithGroups - 26],
    ).padding(0.24);
    const root = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${rowHeightWithGroups}`)
        .attr("width", chartWidth)
        .attr("height", rowHeightWithGroups)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Interval flow")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto min-w-[34rem] overflow-visible");
    const axis = root
        .append("g")
        .attr("transform", `translate(0,38)`)
        .call(
            axisTop(xScale as never)
                .ticks(Math.min(8, Math.max(3, Math.floor(chartWidth / 110))))
                .tickSize(-(rowHeightWithGroups - 64))
                .tickPadding(8),
        );
    axis.select(".domain").remove();
    axis.selectAll(".tick line").attr("class", "stroke-border/70");
    axis.selectAll(".tick text")
        .attr("class", "fill-muted-foreground")
        .attr("font-size", 10)
        .attr("font-family", "inherit");
    const position = new Map(
        nodes.map(
            (item, index) =>
                [
                    item.label,
                    { x: yScale(String(index)) ?? 48, y: (yScale(String(index)) ?? 48) + yScale.bandwidth() / 2 },
                ] as const,
        ),
    );
    const markerId = `visual-interval-flow-arrow-${markerSequence++}`;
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
    marker.append("path").attr("d", "M 0 0 L 8 4 L 0 8 z").attr("class", "fill-muted-foreground");
    const edgeLayer = root.append("g").attr("aria-hidden", "true");
    node.edges.forEach((edge, index) => {
        const from = nodes.find((item) => item.label === edge.from);
        const to = nodes.find((item) => item.label === edge.to);
        const fromPosition = position.get(edge.from);
        const toPosition = position.get(edge.to);
        if (!from || !to || !fromPosition || !toPosition) {
            return;
        }
        const startX = positionFor(from.end);
        const endX = positionFor(to.start);
        const controlX = startX === endX ? startX + 20 : (startX + endX) / 2;
        edgeLayer
            .append("path")
            .attr(
                "d",
                `M${startX},${fromPosition.y} C${controlX},${fromPosition.y} ${controlX},${toPosition.y} ${endX},${toPosition.y}`,
            )
            .attr("fill", "none")
            .attr("marker-end", `url(#${markerId})`)
            .attr("stroke-width", edge.value === undefined ? 1.5 : 1.5 + Math.min(4, Math.abs(edge.value) / 20))
            .attr(
                "class",
                `${visualFamilyPalette(edge.tone, colorFamilies.familyByLabel.get(edge.from) ?? index, colorFamilies.variantByLabel.get(edge.from) ?? 0).edge} transition-opacity motion-reduce:transition-none`,
            )
            .attr(
                "style",
                visualPaletteStyle(
                    visualFamilyPalette(
                        edge.tone,
                        colorFamilies.familyByLabel.get(edge.from) ?? index,
                        colorFamilies.variantByLabel.get(edge.from) ?? 0,
                    ),
                ),
            )
            .attr("pointer-events", "stroke");
    });
    let currentGroup = "";
    rows.forEach((row, index) => {
        const item = row.item;
        const rowPosition = position.get(item.label);
        if (!rowPosition) {
            return;
        }
        if (row.group && row.group !== currentGroup) {
            currentGroup = row.group;
            root.append("text")
                .attr("x", 8)
                .attr("y", rowPosition.y - rowHeight / 2 - 4)
                .attr("class", "fill-primary font-semibold")
                .attr("font-size", 10)
                .text(row.group);
        }
        const group = root
            .append("g")
            .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none")
            .attr("role", "graphics-symbol")
            .attr(
                "aria-label",
                `${item.label}: ${item.start} - ${item.end}${item.endLabel ? ` · ${item.endLabel}` : ""}`,
            );
        group
            .append("text")
            .attr("x", 8)
            .attr("y", rowPosition.y + 4)
            .attr("class", "fill-foreground")
            .attr("font-size", 11)
            .text(truncateLabel(item.label, chartWidth < 720 ? 16 : 22));
        group
            .append("line")
            .attr("x1", positionFor(item.start))
            .attr("x2", positionFor(item.end))
            .attr("y1", rowPosition.y)
            .attr("y2", rowPosition.y)
            .attr("stroke-width", 4)
            .attr("stroke-linecap", "round")
            .attr(
                "class",
                visualFamilyPalette(
                    item.tone,
                    colorFamilies.familyByLabel.get(item.label) ?? index,
                    colorFamilies.variantByLabel.get(item.label) ?? 0,
                ).edge,
            )
            .attr(
                "style",
                visualPaletteStyle(
                    visualFamilyPalette(
                        item.tone,
                        colorFamilies.familyByLabel.get(item.label) ?? index,
                        colorFamilies.variantByLabel.get(item.label) ?? 0,
                    ),
                ),
            );
        group
            .append("circle")
            .attr("cx", positionFor(item.start))
            .attr("cy", rowPosition.y)
            .attr("r", 3)
            .attr(
                "class",
                `${visualFamilyPalette(item.tone, colorFamilies.familyByLabel.get(item.label) ?? index, colorFamilies.variantByLabel.get(item.label) ?? 0).fill} stroke-background stroke-2`,
            )
            .attr(
                "style",
                visualPaletteStyle(
                    visualFamilyPalette(
                        item.tone,
                        colorFamilies.familyByLabel.get(item.label) ?? index,
                        colorFamilies.variantByLabel.get(item.label) ?? 0,
                    ),
                ),
            );
        group
            .append("circle")
            .attr("cx", positionFor(item.end))
            .attr("cy", rowPosition.y)
            .attr("r", 3.5)
            .attr(
                "class",
                `${visualFamilyPalette(item.tone, colorFamilies.familyByLabel.get(item.label) ?? index, colorFamilies.variantByLabel.get(item.label) ?? 0).fill} stroke-background stroke-2`,
            )
            .attr(
                "style",
                visualPaletteStyle(
                    visualFamilyPalette(
                        item.tone,
                        colorFamilies.familyByLabel.get(item.label) ?? index,
                        colorFamilies.variantByLabel.get(item.label) ?? 0,
                    ),
                ),
            );
        if (item.endLabel) {
            group
                .append("text")
                .attr("x", positionFor(item.end) + 7)
                .attr("y", rowPosition.y + 4)
                .attr("class", "fill-muted-foreground")
                .attr("font-size", 10)
                .text(truncateLabel(item.endLabel, 18));
        }
        group.append("title").text(item.detail ? `${item.label}: ${item.detail}` : item.label);
        group
            .on("pointerenter", () => {
                root.selectAll<SVGGElement, unknown>("g").classed("opacity-25", true);
                group.classed("opacity-100", true);
            })
            .on("pointerleave", () => {
                root.selectAll<SVGGElement, unknown>("g").classed("opacity-25", false);
            });
    });
}

function intervalColorFamilies(items: VisualIntervalFlowNode["items"]): {
    familyByLabel: Map<string, number>;
    variantByLabel: Map<string, number>;
} {
    const familyByGroup = new Map<string, number>();
    const variantCountByFamily = new Map<number, number>();
    const familyByLabel = new Map<string, number>();
    const variantByLabel = new Map<string, number>();
    let nextFamily = 0;
    for (const item of items) {
        const groupKey = item.group ? `group:${item.group}` : `item:${item.label}`;
        let family = familyByGroup.get(groupKey);
        if (family === undefined) {
            family = nextFamily;
            familyByGroup.set(groupKey, family);
            nextFamily += 1;
        }
        const variant = variantCountByFamily.get(family) ?? 0;
        variantCountByFamily.set(family, variant + 1);
        familyByLabel.set(item.label, family);
        variantByLabel.set(item.label, variant);
    }
    return { familyByLabel, variantByLabel };
}

function dimensionNumber(value: VisualDataValue, kind: VisualIntervalFlowNode["dimension"]["kind"]): number {
    return kind === "temporal" ? Date.parse(String(value)) : Number(value);
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0 overflow-x-auto" />
  </section>
</template>
