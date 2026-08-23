import { extent } from "d3-array";
import { axisBottom, axisLeft } from "d3-axis";
import { select } from "d3-selection";
import { scaleBand } from "d3-scale";
import { PLOT_HEIGHT } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { createPlotSvg, styleCategoryAxis } from "./svg";
import { categoryValues, numberValue, seriesFor, seriesValuesFor } from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { PlotRenderContext } from "./types";
export function renderHeatmap(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = {
        width,
        height: PLOT_HEIGHT,
        plotLeft: 86,
        plotRight: width - 24,
        plotTop: 28,
        plotBottom: PLOT_HEIGHT - 48,
    };
    const categories = categoryValues(node);
    const rows = seriesValuesFor(node);
    const xScale = scaleBand(categories, [bounds.plotLeft, bounds.plotRight]).padding(0.08);
    const yScale = scaleBand(rows, [bounds.plotTop, bounds.plotBottom]).padding(0.08);
    const values = node.data.map((datum) => numberValue(datum, node.encoding.y.field));
    const [minimum = 0, maximum = 1] = extent(values);
    const span = Math.max(maximum - minimum, 1);
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const xAxis = svg
        .append("g")
        .attr("transform", `translate(0,${bounds.plotBottom})`)
        .call(axisBottom(xScale).tickSize(0).tickPadding(11));
    styleCategoryAxis(xAxis);
    const yAxis = svg
        .append("g")
        .attr("transform", `translate(${bounds.plotLeft},0)`)
        .call(axisLeft(yScale).tickSize(0).tickPadding(10));
    styleCategoryAxis(yAxis);
    const cells = svg
        .append("g")
        .selectAll<SVGGElement, VisualDatum>("g")
        .data(node.data)
        .join("g")
        .attr("class", "cursor-pointer");
    cells
        .append("rect")
        .attr("x", (datum) => xScale(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .attr("y", (datum) => yScale(seriesFor(node, datum)) ?? bounds.plotTop)
        .attr("width", xScale.bandwidth())
        .attr("height", yScale.bandwidth())
        .attr("rx", 4)
        .attr("class", "fill-chart-1 transition-opacity motion-reduce:transition-none")
        .attr("fill-opacity", (datum) => 0.12 + ((numberValue(datum, node.encoding.y.field) - minimum) / span) * 0.72);
    cells
        .append("text")
        .attr(
            "x",
            (datum) => (xScale(String(datum[node.encoding.x.field])) ?? bounds.plotLeft) + xScale.bandwidth() / 2,
        )
        .attr("y", (datum) => (yScale(seriesFor(node, datum)) ?? bounds.plotTop) + yScale.bandwidth() / 2 + 4)
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "pointer-events-none fill-foreground tabular-nums")
        .text((datum) => formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale));
    cells
        .on("pointerenter", (_event, datum) => {
            cells.classed("opacity-30", (candidate) => candidate !== datum);
            onReadout(
                `${datum[node.encoding.x.field]} · ${seriesFor(node, datum)} · ${formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale)}`,
            );
        })
        .on("pointerleave", () => {
            cells.classed("opacity-30", false);
            onReadout(null);
        });
    const legend = select(context.container)
        .insert("div", "svg")
        .attr("class", "flex items-center justify-end gap-2 pb-1 text-xs text-muted-foreground tabular-nums");
    legend.append("span").text(formatPlotValue(node, minimum, locale));
    legend.append("span").attr("class", "h-2 w-20 rounded-sm bg-chart-1/20");
    legend.append("span").text(formatPlotValue(node, maximum, locale));
}
