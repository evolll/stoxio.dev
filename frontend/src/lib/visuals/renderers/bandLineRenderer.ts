import { area, curveStepAfter, line } from "d3-shape";
import { PLOT_HEIGHT } from "../geometry/shared";
import { renderPlotAnnotations } from "./annotations";
import { formatLineReadout } from "./format";
import { renderPlotLegend } from "./legend";
import { renderCategoryInteraction } from "./categoryInteraction";
import { seriesData } from "./plotData";
import { createPlotSvg } from "./svg";
import { createPlotColorTheme } from "./theme";
import {
    categoryValues,
    createPointCategoryScale,
    createValueScale,
    drawVerticalAxes,
    numberValue,
    seriesValuesFor,
    verticalBounds,
} from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { PlotRenderContext } from "./types";
export function renderBandLine(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = verticalBounds(width);
    const categories = categoryValues(node);
    const seriesValues = seriesValuesFor(node);
    const categoryScale = createPointCategoryScale(node, [bounds.plotLeft, bounds.plotRight]);
    const values = node.data.flatMap((datum) => [
        numberValue(datum, node.encoding.y.field),
        numberValue(datum, node.encoding.low!.field),
        numberValue(datum, node.encoding.high!.field),
    ]);
    const valueScale = createValueScale(node, values, [bounds.plotBottom, bounds.plotTop]);
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const seriesTheme = createPlotColorTheme(seriesValues);
    drawVerticalAxes(svg, categoryScale.scale, valueScale, bounds, width);
    renderPlotAnnotations({
        svg,
        node,
        ...bounds,
        valueAxis: "y",
        valuePosition: (value) => valueScale(value),
        categoryPosition: (category) => categoryScale.position(String(category)),
    });
    const bandGenerator = area<VisualDatum>()
        .x((datum) => categoryScale.position(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .y0((datum) => valueScale(numberValue(datum, node.encoding.low!.field)))
        .y1((datum) => valueScale(numberValue(datum, node.encoding.high!.field)));
    const lineGenerator = line<VisualDatum>()
        .defined((datum) => Number.isFinite(numberValue(datum, node.encoding.y.field)))
        .x((datum) => categoryScale.position(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .y((datum) => valueScale(numberValue(datum, node.encoding.y.field)));
    if (node.curve === "step") {
        bandGenerator.curve(curveStepAfter);
        lineGenerator.curve(curveStepAfter);
    }
    const seriesGroups = svg
        .append("g")
        .selectAll<SVGGElement, string>("g")
        .data(seriesValues)
        .join("g")
        .attr("class", (series) => `${seriesTheme(series).textClass} transition-opacity motion-reduce:transition-none`);
    seriesGroups
        .append("path")
        .attr("d", (series) => bandGenerator(seriesData(node, series)))
        .attr("fill", "currentColor")
        .attr("fill-opacity", 0.13)
        .attr("stroke", "none");
    seriesGroups
        .append("path")
        .attr("d", (series) => lineGenerator(seriesData(node, series)))
        .attr("fill", "none")
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2.3)
        .attr("stroke-dasharray", (series) => seriesTheme(series).dasharray ?? null);
    renderCategoryInteraction(
        svg,
        bounds,
        categories,
        categoryScale.position,
        (category) => {
            const points = node.data.filter((datum) => String(datum[node.encoding.x.field]) === category);
            onReadout(
                formatLineReadout(
                    node,
                    category,
                    points.map((datum) => ({
                        key: category,
                        category,
                        series: node.encoding.series ? String(datum[node.encoding.series.field]) : "",
                        value: numberValue(datum, node.encoding.y.field),
                        datum,
                        x: 0,
                        y: 0,
                    })),
                    locale,
                ),
            );
        },
        () => onReadout(null),
    );
    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => seriesTheme(series).backgroundClass,
        onActivate: (series) => seriesGroups.classed("opacity-25", (candidate) => candidate !== series),
        onClear: () => seriesGroups.classed("opacity-25", false),
        swatchMode: "line",
    });
}
