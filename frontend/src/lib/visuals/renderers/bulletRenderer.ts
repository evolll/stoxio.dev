import { scaleBand } from "d3-scale";
import type { VisualDatum } from "../types";
import { formatPlotValue } from "./format";
import { createPlotSvg } from "./svg";
import { categoryValues, createValueScale, numberValue } from "./plotHelpers";
import { drawHorizontalAxes, horizontalBounds } from "./cartesianAxes";
import type { PlotRenderContext } from "./types";
export function renderBullet(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = horizontalBounds(width);
    const categories = categoryValues(node);
    const values = node.data.flatMap((datum) => [
        numberValue(datum, node.encoding.y.field),
        numberValue(datum, node.encoding.target!.field),
    ]);
    const xScale = createValueScale(node, values, [bounds.plotLeft, bounds.plotRight]);
    const yScale = scaleBand(categories, [bounds.plotTop, bounds.plotBottom]).padding(0.28);
    const svg = createPlotSvg(context.container, width, 300, context.ariaLabel);
    drawHorizontalAxes(svg, xScale, yScale, bounds);
    const marks = svg
        .append("g")
        .selectAll<SVGGElement, VisualDatum>("g")
        .data(node.data)
        .join("g")
        .attr("class", "cursor-pointer transition-opacity motion-reduce:transition-none");
    marks
        .append("rect")
        .attr("x", xScale(0))
        .attr(
            "y",
            (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth() * 0.23,
        )
        .attr("width", (datum) => xScale(numberValue(datum, node.encoding.y.field)) - xScale(0))
        .attr("height", yScale.bandwidth() * 0.54)
        .attr("rx", 4)
        .attr("class", "fill-chart-1");
    marks
        .append("line")
        .attr("x1", (datum) => xScale(numberValue(datum, node.encoding.target!.field)))
        .attr("x2", (datum) => xScale(numberValue(datum, node.encoding.target!.field)))
        .attr("y1", (datum) => yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop)
        .attr("y2", (datum) => (yScale(String(datum[node.encoding.x.field])) ?? bounds.plotTop) + yScale.bandwidth())
        .attr("class", "stroke-foreground stroke-[2]");
    marks
        .on("pointerenter", (_event, datum) => {
            marks.classed("opacity-25", (candidate) => candidate !== datum);
            onReadout(
                `${datum[node.encoding.x.field]} · ${formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale)} / ${formatPlotValue(node, numberValue(datum, node.encoding.target!.field), locale)}`,
            );
        })
        .on("pointerleave", () => {
            marks.classed("opacity-25", false);
            onReadout(null);
        });
}
