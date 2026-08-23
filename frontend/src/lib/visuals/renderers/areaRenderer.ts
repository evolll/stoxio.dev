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
    createPointCategoryScale,
    createValueScale,
    drawVerticalAxes,
    numberValue,
    seriesValuesFor,
    verticalBounds,
} from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";
import type { PlotRenderContext } from "./types";
export function renderArea(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = verticalBounds(width);
    const categories = node.data.map((datum) => String(datum[node.encoding.x.field]));
    const seriesValues = seriesValuesFor(node);
    const categoryScale = createPointCategoryScale(node, [bounds.plotLeft, bounds.plotRight]);
    const valueScale = createValueScale(
        node,
        node.data.map((datum) => numberValue(datum, node.encoding.y.field)),
        [bounds.plotBottom, bounds.plotTop],
    );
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
    const baseline = node.scale === "log" ? valueScale(valueDomainMinimum(node)) : valueScale(0);
    const areaGenerator = area<VisualDatum>()
        .defined((datum) => Number.isFinite(numberValue(datum, node.encoding.y.field)))
        .x((datum) => categoryScale.position(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .y0(baseline)
        .y1((datum) => valueScale(numberValue(datum, node.encoding.y.field)));
    const lineGenerator = line<VisualDatum>()
        .defined((datum) => Number.isFinite(numberValue(datum, node.encoding.y.field)))
        .x((datum) => categoryScale.position(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .y((datum) => valueScale(numberValue(datum, node.encoding.y.field)));
    if (node.curve === "step") {
        areaGenerator.curve(curveStepAfter);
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
        .attr("d", (series) => areaGenerator(seriesData(node, series)))
        .attr("fill", "currentColor")
        .attr("fill-opacity", 0.16)
        .attr("stroke", "none");
    seriesGroups
        .append("path")
        .attr("d", (series) => lineGenerator(seriesData(node, series)))
        .attr("fill", "none")
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2.2)
        .attr("stroke-dasharray", (series) => seriesTheme(series).dasharray ?? null);
    renderCategoryInteraction(
        svg,
        bounds,
        Array.from(new Set(categories)),
        categoryScale.position,
        (category) => {
            const points = node.data
                .filter((datum) => String(datum[node.encoding.x.field]) === category)
                .filter((datum) => Number.isFinite(numberValue(datum, node.encoding.y.field)))
                .map((datum) => ({
                    category,
                    series: node.encoding.series ? String(datum[node.encoding.series.field]) : "",
                    value: numberValue(datum, node.encoding.y.field),
                }));
            onReadout(
                formatLineReadout(
                    node,
                    category,
                    points.map((point) => ({
                        key: `${point.category}:${point.series}`,
                        category: point.category,
                        series: point.series,
                        value: point.value,
                        datum: {},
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

function valueDomainMinimum(node: VisualPlotNode): number {
    const values = node.data.map((datum) => numberValue(datum, node.encoding.y.field)).filter((value) => value > 0);
    return values.length > 0 ? Math.min(...values) : 1;
}
