<script setup lang="ts">
import { shallowRef, useTemplateRef, watchEffect } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { axisLeft } from "d3-axis";
import { scaleLinear, scalePoint } from "d3-scale";
import { select } from "d3-selection";
import { line } from "d3-shape";
import { useI18n } from "vue-i18n";
import { formatVisualValue } from "@/lib/visuals/formats";
import type { VisualParallelDimension, VisualParallelNode, VisualParallelRow, VisualTone } from "@/lib/visuals/types";

const props = defineProps<{
    node: VisualParallelNode;
}>();

const toneStyles: Record<VisualTone, string> = {
    neutral: "stroke-muted-foreground",
    primary: "stroke-primary",
    info: "stroke-chart-2",
    success: "stroke-chart-3",
    warning: "stroke-chart-4",
    danger: "stroke-destructive",
};

const { locale } = useI18n();
const host = useTemplateRef<HTMLElement>("host");
const width = shallowRef(700);
const chartHeight = 380;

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
    renderParallel(container, props.node, width.value, locale.value);
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});

function renderParallel(
    container: HTMLElement,
    node: VisualParallelNode,
    chartWidth: number,
    currentLocale: string,
): void {
    const margin = { top: 42, right: chartWidth < 560 ? 86 : 128, bottom: 24, left: chartWidth < 560 ? 28 : 46 };
    const xScale = scalePoint<string>()
        .domain(node.dimensions.map((item) => item.key))
        .range([margin.left, chartWidth - margin.right]);
    const scales = new Map(
        node.dimensions.map((dimension) => [dimension.key, dimensionScale(dimension, node.rows, chartHeight, margin)]),
    );
    const valueLine = line<[number, number]>();
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${chartWidth} ${chartHeight}`)
        .attr("width", chartWidth)
        .attr("height", chartHeight)
        .attr("role", "img")
        .attr("aria-label", node.label ?? "Parallel coordinates diagram")
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full overflow-visible");
    const axisSelection = svg
        .append("g")
        .selectAll<SVGGElement, VisualParallelDimension>("g")
        .data(node.dimensions)
        .join("g")
        .attr("transform", (dimension) => `translate(${xScale(dimension.key) ?? margin.left},0)`)
        .attr("class", "text-muted-foreground");
    axisSelection.each(function (dimension) {
        const axis = scales.get(dimension.key);
        if (!axis) {
            return;
        }
        select(this).call(axisLeft(axis).ticks(5) as never);
    });
    axisSelection.selectAll(".domain, .tick line").attr("class", "stroke-border");
    axisSelection.selectAll(".tick text").attr("class", "fill-muted-foreground").attr("font-size", 10);
    axisSelection
        .append("text")
        .attr("y", margin.top - 18)
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 500)
        .attr("class", "fill-foreground")
        .text((dimension) => dimension.label);
    const paths = svg
        .append("g")
        .selectAll<SVGPathElement, VisualParallelRow>("path")
        .data(node.rows)
        .join("path")
        .attr(
            "d",
            (row) =>
                valueLine(
                    node.dimensions.map((dimension) => {
                        const x = xScale(dimension.key) ?? margin.left;
                        const scale = scales.get(dimension.key);
                        return [x, scale ? scale(row.values[dimension.key]) : margin.top] as [number, number];
                    }),
                ) ?? "",
        )
        .attr("fill", "none")
        .attr("stroke-width", 1.8)
        .attr("stroke-linecap", "round")
        .attr("stroke-linejoin", "round")
        .attr(
            "class",
            (row) =>
                `${toneStyles[row.tone]} opacity-55 cursor-pointer outline-none transition-opacity motion-reduce:transition-none`,
        )
        .attr("role", "graphics-symbol")
        .attr("aria-label", (row) => rowReadout(row, node.dimensions, currentLocale));
    paths.append("title").text((row) => rowReadout(row, node.dimensions, currentLocale));
    const labels = svg
        .append("g")
        .selectAll<SVGTextElement, VisualParallelRow>("text")
        .data(node.rows)
        .join("text")
        .attr("x", chartWidth - margin.right + 10)
        .attr("y", (row) => {
            const lastDimension = node.dimensions[node.dimensions.length - 1]!;
            return (scales.get(lastDimension.key)?.(row.values[lastDimension.key]) ?? margin.top) + 4;
        })
        .attr("font-family", "inherit")
        .attr("font-size", 10.5)
        .attr("class", "pointer-events-none fill-foreground")
        .text((row) => row.label);
    paths.on("pointerenter", (_event, row) => activate(row)).on("pointerleave", clear);
    function activate(row: VisualParallelRow): void {
        paths.classed("opacity-12", (candidate) => candidate !== row);
        labels.classed("opacity-25", (candidate) => candidate !== row);
        paths.attr("stroke-width", (candidate) => (candidate === row ? 3 : 1.8));
    }

    function clear(): void {
        paths.classed("opacity-12", false);
        labels.classed("opacity-25", false);
        paths.attr("stroke-width", 1.8);
    }
}

function dimensionScale(
    dimension: VisualParallelDimension,
    rows: VisualParallelRow[],
    height: number,
    margin: { top: number; bottom: number },
) {
    const values = rows.map((row) => row.values[dimension.key]);
    const minimum = Math.min(...values);
    const maximum = Math.max(...values);
    const padding = minimum === maximum ? Math.max(Math.abs(minimum) * 0.1, 1) : (maximum - minimum) * 0.08;
    return scaleLinear()
        .domain([minimum - padding, maximum + padding])
        .range([height - margin.bottom, margin.top]);
}

function rowReadout(row: VisualParallelRow, dimensions: VisualParallelDimension[], currentLocale: string): string {
    const values = dimensions.map(
        (dimension) => `${dimension.label}: ${formatValue(row.values[dimension.key], dimension.format, currentLocale)}`,
    );
    return `${row.label}: ${values.join(", ")}`;
}

function formatValue(value: number, format: VisualParallelDimension["format"], currentLocale: string): string {
    return formatVisualValue(value, format, currentLocale);
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0" />
  </section>
</template>
