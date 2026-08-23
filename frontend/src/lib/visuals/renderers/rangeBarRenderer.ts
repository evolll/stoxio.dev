import { scaleBand } from "d3-scale";
import type { VisualDatum } from "../types";
import { renderPlotAnnotations } from "./annotations";
import { formatPlotValue } from "./format";
import { categoryValues, createValueScale, numberValue } from "./plotHelpers";
import { createPlotSvg } from "./svg";
import { drawHorizontalAxes, horizontalBounds } from "./cartesianAxes";
import type { PlotRenderContext } from "./types";

export function renderRangeBar(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = horizontalBounds(width);
    const categories = categoryValues(node);
    const lowField = node.encoding.low!.field;
    const highField = node.encoding.high!.field;
    const closeField = node.encoding.y.field;
    const values = node.data.flatMap((datum) => [
        numberValue(datum, lowField),
        numberValue(datum, highField),
        numberValue(datum, closeField),
    ]);
    const xScale = createValueScale(node, values, [bounds.plotLeft, bounds.plotRight]);
    const yScale = scaleBand(categories, [bounds.plotTop, bounds.plotBottom]).padding(0.28);
    const svg = createPlotSvg(context.container, width, bounds.height, context.ariaLabel);
    drawHorizontalAxes(svg, xScale, yScale, bounds);
    renderPlotAnnotations({
        svg,
        node,
        ...bounds,
        valueAxis: "x",
        valuePosition: (value) => xScale(value),
        categoryPosition: (category) => {
            const position = yScale(String(category));
            return position === undefined ? undefined : position + yScale.bandwidth() / 2;
        },
    });
    const groups = svg
        .append("g")
        .selectAll<SVGGElement, VisualDatum>("g")
        .data(node.data)
        .join("g")
        .attr("class", "cursor-pointer transition-opacity motion-reduce:transition-none")
        .attr("role", "graphics-symbol");
    groups
        .append("line")
        .attr("x1", (datum) => xScale(numberValue(datum, lowField)))
        .attr("x2", (datum) => xScale(numberValue(datum, highField)))
        .attr(
            "y1",
            (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth() / 2,
        )
        .attr(
            "y2",
            (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth() / 2,
        )
        .attr("class", "stroke-chart-1 stroke-[3]");
    groups
        .append("circle")
        .attr("cx", (datum) => xScale(numberValue(datum, lowField)))
        .attr(
            "cy",
            (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth() / 2,
        )
        .attr("r", 5)
        .attr("class", "fill-background stroke-chart-1 stroke-[2]");
    groups
        .append("circle")
        .attr("cx", (datum) => xScale(numberValue(datum, highField)))
        .attr(
            "cy",
            (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth() / 2,
        )
        .attr("r", 5)
        .attr("class", "fill-chart-1");
    groups
        .append("circle")
        .attr("cx", (datum) => xScale(numberValue(datum, closeField)))
        .attr(
            "cy",
            (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth() / 2,
        )
        .attr("r", 4.5)
        .attr("class", "fill-background stroke-primary stroke-[2.5]");
    groups
        .on("pointerenter", (_event, datum) => {
            groups.classed("opacity-25", (candidate) => candidate !== datum);
            onReadout(
                `${datum[node.encoding.x.field]} · ${formatPlotValue(node, numberValue(datum, lowField), locale)} - ${formatPlotValue(node, numberValue(datum, highField), locale)} · ${formatPlotValue(node, numberValue(datum, closeField), locale)}`,
            );
        })
        .on("pointerleave", () => {
            groups.classed("opacity-25", false);
            onReadout(null);
        });
}
