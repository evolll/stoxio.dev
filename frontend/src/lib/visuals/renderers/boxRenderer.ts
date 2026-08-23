import { scaleBand } from "d3-scale";
import type { VisualDatum } from "../types";
import { PLOT_HEIGHT } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { createPlotSvg } from "./svg";
import { categoryValues, createValueScale, numberValue } from "./plotHelpers";
import { drawHorizontalAxes, horizontalBounds } from "./cartesianAxes";
import type { PlotRenderContext } from "./types";

interface BoxBounds {
    height: number;
    plotBottom: number;
    plotLeft: number;
    plotRight: number;
    plotTop: number;
}

export function renderBox(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const categories = categoryValues(node);
    const lowField = node.encoding.low!.field;
    const q1Field = node.encoding.q1!.field;
    const medianField = node.encoding.y.field;
    const q3Field = node.encoding.q3!.field;
    const highField = node.encoding.high!.field;
    const values = node.data.flatMap((datum) => [
        numberValue(datum, lowField),
        numberValue(datum, q1Field),
        numberValue(datum, medianField),
        numberValue(datum, q3Field),
        numberValue(datum, highField),
    ]);
    const baseBounds = horizontalBounds(width);
    const bounds: BoxBounds = {
        height: Math.max(PLOT_HEIGHT, categories.length * 56 + 72),
        plotBottom: Math.max(PLOT_HEIGHT, categories.length * 56 + 72) - 42,
        plotLeft: baseBounds.plotLeft,
        plotRight: baseBounds.plotRight,
        plotTop: baseBounds.plotTop,
    };
    const xScale = createValueScale(node, values, [bounds.plotLeft, bounds.plotRight]);
    const yScale = scaleBand(categories, [bounds.plotTop, bounds.plotBottom]).paddingInner(0.22).paddingOuter(0.18);
    const svg = createPlotSvg(context.container, width, bounds.height, context.ariaLabel);
    drawHorizontalAxes(svg, xScale, yScale, bounds);

    const marks = svg
        .append("g")
        .selectAll<SVGGElement, VisualDatum>("g")
        .data(node.data)
        .join("g")
        .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none")
        .attr("role", "graphics-symbol")
        .attr("aria-label", (datum) =>
            boxReadout(node, datum, lowField, q1Field, medianField, q3Field, highField, locale),
        );

    marks
        .append("title")
        .text((datum) => boxReadout(node, datum, lowField, q1Field, medianField, q3Field, highField, locale));

    marks
        .append("line")
        .attr("x1", (datum) => xScale(numberValue(datum, lowField)))
        .attr("x2", (datum) => xScale(numberValue(datum, highField)))
        .attr("y1", (datum) => rowCenter(datum, node, yScale, bounds))
        .attr("y2", (datum) => rowCenter(datum, node, yScale, bounds))
        .attr("class", "stroke-muted-foreground stroke-[1.5]");

    marks
        .append("line")
        .attr("x1", (datum) => xScale(numberValue(datum, lowField)))
        .attr("x2", (datum) => xScale(numberValue(datum, lowField)))
        .attr("y1", (datum) => rowCenter(datum, node, yScale, bounds) - 9)
        .attr("y2", (datum) => rowCenter(datum, node, yScale, bounds) + 9)
        .attr("class", "stroke-chart-1 stroke-[1.5]");

    marks
        .append("line")
        .attr("x1", (datum) => xScale(numberValue(datum, highField)))
        .attr("x2", (datum) => xScale(numberValue(datum, highField)))
        .attr("y1", (datum) => rowCenter(datum, node, yScale, bounds) - 9)
        .attr("y2", (datum) => rowCenter(datum, node, yScale, bounds) + 9)
        .attr("class", "stroke-chart-1 stroke-[1.5]");

    marks
        .append("rect")
        .attr("x", (datum) => xScale(numberValue(datum, q1Field)))
        .attr("y", (datum) => rowCenter(datum, node, yScale, bounds) - yScale.bandwidth() * 0.32)
        .attr("width", (datum) =>
            Math.max(3, xScale(numberValue(datum, q3Field)) - xScale(numberValue(datum, q1Field))),
        )
        .attr("height", yScale.bandwidth() * 0.64)
        .attr("rx", 5)
        .attr("class", "fill-chart-1/20 stroke-chart-1 stroke-[1.5]");

    marks
        .append("line")
        .attr("x1", (datum) => xScale(numberValue(datum, medianField)))
        .attr("x2", (datum) => xScale(numberValue(datum, medianField)))
        .attr("y1", (datum) => rowCenter(datum, node, yScale, bounds) - yScale.bandwidth() * 0.36)
        .attr("y2", (datum) => rowCenter(datum, node, yScale, bounds) + yScale.bandwidth() * 0.36)
        .attr("class", "stroke-foreground stroke-[2.5]");

    marks
        .append("text")
        .attr("x", (datum) => medianLabelPosition(datum, node, xScale, bounds).x)
        .attr("y", (datum) => rowCenter(datum, node, yScale, bounds) + 4)
        .attr("text-anchor", (datum) => medianLabelPosition(datum, node, xScale, bounds).anchor)
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none fill-foreground tabular-nums")
        .text((datum) => formatPlotValue(node, numberValue(datum, medianField), locale));

    marks.on("pointerenter", (_event, datum) => activate(datum)).on("pointerleave", clear);

    function activate(datum: VisualDatum): void {
        marks.classed("opacity-25", (candidate) => candidate !== datum);
        onReadout(boxReadout(node, datum, lowField, q1Field, medianField, q3Field, highField, locale));
    }

    function clear(): void {
        marks.classed("opacity-25", false);
        onReadout(null);
    }
}

function rowCenter(
    datum: VisualDatum,
    node: PlotRenderContext["node"],
    yScale: { (value: string): number | undefined; bandwidth: () => number },
    bounds: Pick<BoxBounds, "plotTop">,
): number {
    const position = yScale(String(datum[node.encoding.x.field]));
    return (position ?? bounds.plotTop) + yScale.bandwidth() / 2;
}

function medianLabelPosition(
    datum: VisualDatum,
    node: PlotRenderContext["node"],
    xScale: (value: number) => number,
    bounds: Pick<BoxBounds, "plotRight">,
): { anchor: "start" | "end"; x: number } {
    const q3 = xScale(numberValue(datum, node.encoding.q3!.field));
    return q3 + 48 <= bounds.plotRight ? { anchor: "start", x: q3 + 10 } : { anchor: "end", x: q3 - 10 };
}

function boxReadout(
    node: PlotRenderContext["node"],
    datum: VisualDatum,
    lowField: string,
    q1Field: string,
    medianField: string,
    q3Field: string,
    highField: string,
    locale: string,
): string {
    const category = String(datum[node.encoding.x.field]);
    const values = [lowField, q1Field, medianField, q3Field, highField]
        .map((field) => formatPlotValue(node, numberValue(datum, field), locale))
        .join(" · ");
    return `${category} · ${values}`;
}
