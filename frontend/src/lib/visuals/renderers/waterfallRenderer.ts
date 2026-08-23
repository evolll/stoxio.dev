import { scaleBand, scaleLinear } from "d3-scale";
import type { VisualDatum } from "../types";
import { PLOT_HEIGHT } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { categoryValues, drawVerticalAxes, numberValue, valueDomain, verticalBounds } from "./plotHelpers";
import { createPlotSvg } from "./svg";
import type { PlotRenderContext } from "./types";

type WaterfallRole = "start" | "delta" | "total";

interface WaterfallRange {
    category: string;
    value: number;
    start: number;
    end: number;
    role: WaterfallRole;
}

export function renderWaterfall(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = verticalBounds(width);
    const categories = categoryValues(node);
    const rows = categories.map((category) =>
        node.data.find((datum) => String(datum[node.encoding.x.field]) === category),
    );
    const ranges: WaterfallRange[] = [];
    let cumulative = 0;
    for (const [index, datum] of rows.entries()) {
        if (!datum) {
            continue;
        }
        const value = numberValue(datum, node.encoding.y.field);
        const role = waterfallRole(node, datum);
        if (role === "start" || role === "total") {
            ranges.push({ category: categories[index]!, value, start: 0, end: value, role });
            cumulative = value;
            continue;
        }
        const next = cumulative + value;
        ranges.push({ category: categories[index]!, value, start: cumulative, end: next, role });
        cumulative = next;
    }
    const xScale = scaleBand(categories, [bounds.plotLeft, bounds.plotRight]).padding(0.24);
    const yScale = scaleLinear(valueDomain(node, [0, ...ranges.flatMap((range) => [range.start, range.end])]), [
        bounds.plotBottom,
        bounds.plotTop,
    ]).nice();
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    drawVerticalAxes(svg, xScale, yScale, bounds, width);
    svg.append("g")
        .attr("aria-hidden", "true")
        .attr("class", "pointer-events-none")
        .selectAll<SVGLineElement, { current: WaterfallRange; next: WaterfallRange }>("line")
        .data(ranges.slice(0, -1).map((current, index) => ({ current, next: ranges[index + 1]! })))
        .join("line")
        .attr("x1", (link) => (xScale(link.current.category) ?? bounds.plotLeft) + xScale.bandwidth())
        .attr("x2", (link) => xScale(link.next.category) ?? bounds.plotLeft)
        .attr("y1", (link) => yScale(link.current.end))
        .attr("y2", (link) => yScale(link.current.end))
        .attr("class", "stroke-border stroke-[1.5]");
    const marks = svg
        .append("g")
        .selectAll<SVGGElement, WaterfallRange>("g")
        .data(ranges)
        .join("g")
        .attr("class", "cursor-pointer transition-opacity motion-reduce:transition-none");
    marks
        .append("rect")
        .attr("x", (range) => xScale(range.category) ?? bounds.plotLeft)
        .attr("y", (range) => Math.min(yScale(range.start), yScale(range.end)))
        .attr("width", xScale.bandwidth())
        .attr("height", (range) => Math.max(1, Math.abs(yScale(range.start) - yScale(range.end))))
        .attr("rx", 3)
        .attr("class", (range) => waterfallClass(range));
    marks
        .append("text")
        .attr("x", (range) => (xScale(range.category) ?? bounds.plotLeft) + xScale.bandwidth() / 2)
        .attr("y", (range) => Math.min(yScale(range.start), yScale(range.end)) - 7)
        .attr("text-anchor", "middle")
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "pointer-events-none fill-foreground tabular-nums")
        .text((range) => formatPlotValue(node, range.value, locale));
    marks
        .on("pointerenter", (_event, range) => {
            marks.classed("opacity-25", (candidate) => candidate !== range);
            onReadout(`${range.category} · ${formatPlotValue(node, range.value, locale)}`);
        })
        .on("pointerleave", () => {
            marks.classed("opacity-25", false);
            onReadout(null);
        });
}

function waterfallRole(node: PlotRenderContext["node"], datum: VisualDatum): WaterfallRole {
    const role = node.encoding.role ? datum[node.encoding.role.field] : undefined;
    return role === "start" || role === "delta" || role === "total" ? role : "delta";
}

function waterfallClass(range: WaterfallRange): string {
    if (range.role === "start" || range.role === "total") {
        return "fill-chart-2";
    }
    return range.value >= 0 ? "fill-chart-3" : "fill-destructive";
}
