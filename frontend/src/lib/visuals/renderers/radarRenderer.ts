import { scaleLinear } from "d3-scale";
import { lineRadial } from "d3-shape";
import { PLOT_HEIGHT } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import { seriesData, angleFor } from "./plotData";
import { createPlotSvg } from "./svg";
import { createPlotColorTheme } from "./theme";
import { categoryValues, numberValue, seriesValuesFor } from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { PlotRenderContext } from "./types";
export function renderRadar(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const categories = categoryValues(node);
    const seriesValues = seriesValuesFor(node);
    const centerX = width / 2;
    const centerY = PLOT_HEIGHT / 2 + 6;
    const radius = Math.min(width * 0.32, 112);
    const values = node.data.map((datum) => numberValue(datum, node.encoding.y.field));
    const valueScale = scaleLinear([0, Math.max(...values, 1)], [0, radius]).nice();
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const grid = svg.append("g").attr("transform", `translate(${centerX},${centerY})`).attr("aria-hidden", "true");
    for (let level = 1; level <= 4; level += 1) {
        grid.append("circle")
            .attr("r", (radius * level) / 4)
            .attr("class", "fill-none stroke-border stroke-[1]");
    }
    categories.forEach((_category, index) => {
        const angle = angleFor(index, categories.length);
        grid.append("line")
            .attr("x1", 0)
            .attr("y1", 0)
            .attr("x2", Math.cos(angle) * radius)
            .attr("y2", Math.sin(angle) * radius)
            .attr("class", "stroke-border stroke-[1]");
        svg.append("text")
            .attr("x", centerX + Math.cos(angle) * (radius + 18))
            .attr("y", centerY + Math.sin(angle) * (radius + 18) + 4)
            .attr("text-anchor", Math.abs(Math.cos(angle)) < 0.25 ? "middle" : Math.cos(angle) > 0 ? "start" : "end")
            .attr("font-family", "inherit")
            .attr("font-size", 11)
            .attr("class", "fill-muted-foreground")
            .text(categories[index]);
    });
    const theme = createPlotColorTheme(seriesValues);
    const radarLine = lineRadial<VisualDatum>()
        .angle((_datum, index) => angleFor(index, categories.length))
        .radius((datum) => valueScale(numberValue(datum, node.encoding.y.field)));
    const groups = svg
        .append("g")
        .attr("transform", `translate(${centerX},${centerY})`)
        .selectAll<SVGGElement, string>("g")
        .data(seriesValues)
        .join("g")
        .attr(
            "class",
            (series) => `${theme(series).textClass} cursor-pointer transition-opacity motion-reduce:transition-none`,
        );
    groups
        .append("path")
        .attr("d", (series) => `${radarLine(seriesData(node, series))}Z`)
        .attr("class", "fill-current stroke-current stroke-[1.5]")
        .attr("fill-opacity", 0.12);
    groups
        .selectAll<SVGCircleElement, VisualDatum>("circle")
        .data((series) => seriesData(node, series))
        .join("circle")
        .attr(
            "cx",
            (datum, index) =>
                Math.cos(angleFor(index, categories.length)) * valueScale(numberValue(datum, node.encoding.y.field)),
        )
        .attr(
            "cy",
            (datum, index) =>
                Math.sin(angleFor(index, categories.length)) * valueScale(numberValue(datum, node.encoding.y.field)),
        )
        .attr("r", 3)
        .attr("class", "fill-current");
    groups
        .on("pointerenter", (_event, series) => {
            groups.classed("opacity-25", (candidate) => candidate !== series);
            const valuesText = seriesData(node, series)
                .map((datum) => formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale))
                .join(" · ");
            const label = series || node.label || node.encoding.y.label;
            onReadout(`${label ? `${label} · ` : ""}${valuesText}`);
        })
        .on("pointerleave", () => {
            groups.classed("opacity-25", false);
            onReadout(null);
        });
    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => theme(series).backgroundClass,
        onActivate: (series) => groups.classed("opacity-25", (candidate) => candidate !== series),
        onClear: () => groups.classed("opacity-25", false),
        swatchMode: "line",
    });
}
