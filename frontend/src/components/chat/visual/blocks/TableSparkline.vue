<script setup lang="ts">
import { extent } from "d3-array";
import { select } from "d3-selection";
import { scaleLinear } from "d3-scale";
import { line } from "d3-shape";
import { useTemplateRef, watchEffect } from "vue";

const props = defineProps<{
    values: number[];
}>();

const host = useTemplateRef<HTMLElement>("host");

watchEffect((onCleanup) => {
    const container = host.value;
    if (!container) {
        return;
    }
    select(container).selectAll("*").remove();
    const width = 72;
    const height = 24;
    const [minimum = 0, maximum = 1] = extent(props.values);
    const xScale = scaleLinear([0, Math.max(props.values.length - 1, 1)], [1, width - 1]);
    const yScale = scaleLinear(minimum === maximum ? [minimum - 1, maximum + 1] : [minimum, maximum], [height - 3, 3]);
    const svg = select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${width} ${height}`)
        .attr("width", width)
        .attr("height", height)
        .attr("role", "img")
        .attr("aria-label", `Trend from ${minimum} to ${maximum}`)
        .attr("class", "block h-6 w-[4.5rem] overflow-visible");
    svg.append("path")
        .datum(props.values)
        .attr(
            "d",
            line<number>()
                .x((_value, index) => xScale(index))
                .y((value) => yScale(value)),
        )
        .attr("fill", "none")
        .attr("class", "stroke-chart-2 stroke-[1.75]");
    svg.append("circle")
        .attr("cx", xScale(props.values.length - 1))
        .attr("cy", yScale(props.values[props.values.length - 1] ?? minimum))
        .attr("r", 2.5)
        .attr("class", "fill-chart-2");
    onCleanup(() => {
        select(container).selectAll("*").remove();
    });
});
</script>

<template>
  <span ref="host" class="inline-flex h-6 w-[4.5rem] items-center" />
</template>
