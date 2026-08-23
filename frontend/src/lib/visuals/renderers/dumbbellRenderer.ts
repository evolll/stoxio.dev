import { select } from "d3-selection";
import { scaleBand } from "d3-scale";
import { formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import { createPlotSvg } from "./svg";
import { createPlotColorTheme } from "./theme";
import { categoryValues, createValueScale, numberValue, seriesFor, seriesValuesFor } from "./plotHelpers";
import { drawHorizontalAxes, horizontalBounds } from "./cartesianAxes";
import type { PlotRenderContext } from "./types";
export function renderDumbbell(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = horizontalBounds(width);
    const categories = categoryValues(node);
    const seriesValues = seriesValuesFor(node);
    const xScale = createValueScale(
        node,
        node.data.map((datum) => numberValue(datum, node.encoding.y.field)),
        [bounds.plotLeft, bounds.plotRight],
    );
    const yScale = scaleBand(categories, [bounds.plotTop, bounds.plotBottom]).padding(0.35);
    const svg = createPlotSvg(context.container, width, 300, context.ariaLabel);
    const theme = createPlotColorTheme(seriesValues);
    drawHorizontalAxes(svg, xScale, yScale, bounds);
    const categoryGroups = svg
        .append("g")
        .selectAll<SVGGElement, string>("g")
        .data(categories)
        .join("g")
        .attr("class", "cursor-pointer transition-opacity motion-reduce:transition-none");
    categoryGroups.each(function (category) {
        const rows = node.data.filter((datum) => String(datum[node.encoding.x.field]) === category);
        const center = (yScale(category) ?? bounds.plotTop) + yScale.bandwidth() / 2;
        const left = rows[0];
        const right = rows[1];
        if (!left || !right) {
            return;
        }
        const group = select(this);
        const leftX = xScale(numberValue(left, node.encoding.y.field));
        const rightX = xScale(numberValue(right, node.encoding.y.field));
        group
            .append("line")
            .attr("x1", leftX)
            .attr("x2", rightX)
            .attr("y1", center)
            .attr("y2", center)
            .attr("class", "stroke-border stroke-[2]");
        group
            .append("circle")
            .attr("cx", leftX)
            .attr("cy", center)
            .attr("r", 5)
            .attr("class", `${theme(seriesFor(node, left)).textClass} fill-current`);
        group
            .append("circle")
            .attr("cx", rightX)
            .attr("cy", center)
            .attr("r", 5)
            .attr("class", `${theme(seriesFor(node, right)).textClass} fill-current`);
    });
    categoryGroups
        .on("pointerenter", (_event, category) => {
            categoryGroups.classed("opacity-25", (candidate) => candidate !== category);
            const rows = node.data.filter((datum) => String(datum[node.encoding.x.field]) === category);
            const values = rows
                .map(
                    (datum) =>
                        `${seriesFor(node, datum)} ${formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale)}`,
                )
                .join(" · ");
            onReadout(`${category} · ${values}`);
        })
        .on("pointerleave", () => {
            categoryGroups.classed("opacity-25", false);
            onReadout(null);
        });
    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => theme(series).backgroundClass,
        onActivate: (series) =>
            categoryGroups.classed("opacity-25", (category) => {
                const rows = node.data.filter((datum) => String(datum[node.encoding.x.field]) === category);
                return !rows.some((datum) => seriesFor(node, datum) === series);
            }),
        onClear: () => categoryGroups.classed("opacity-25", false),
    });
}
