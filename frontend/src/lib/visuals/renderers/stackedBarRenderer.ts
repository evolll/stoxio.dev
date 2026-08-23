import { axisLeft, axisTop } from "d3-axis";
import { scaleBand, scaleLinear } from "d3-scale";
import { stack, type Series, type SeriesPoint } from "d3-shape";
import { PLOT_HEIGHT } from "../geometry/shared";
import { renderPlotAnnotations } from "./annotations";
import { formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import { createPlotSvg, styleCategoryAxis, styleValueAxis } from "./svg";
import { createPlotColorTheme, PLOT_THEME } from "./theme";
import { numberValueForSeries } from "./plotData";
import {
    categoryValues,
    createValueScale,
    drawVerticalAxes,
    numberValue,
    seriesFor,
    seriesValuesFor,
    type CartesianBounds,
    verticalBounds,
} from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";
import type { PlotRenderContext } from "./types";
import {
    appearanceDasharray,
    appearanceFor,
    appearanceOpacity,
    appearanceValueFor,
    createAppearancePatterns,
    type AppearancePatterns,
} from "./appearance";

interface StackedMark {
    range: SeriesPoint<VisualDatum>;
    category: string;
    series: string;
    datum: VisualDatum;
}

export function renderStackedBar(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const categories = categoryValues(node);
    const seriesValues = seriesValuesFor(node);
    const stacked = stack<VisualDatum>()
        .keys(seriesValues)
        .value((datum, key) => numberValueForSeries(node, datum, key));
    const seriesDataRows = categories.map((category) => {
        const row: VisualDatum = { [node.encoding.x.field]: category };
        for (const datum of node.data.filter((item) => String(item[node.encoding.x.field]) === category)) {
            row[seriesFor(node, datum)] = numberValue(datum, node.encoding.y.field);
        }
        return row;
    });
    const totals = seriesDataRows.map((datum) =>
        seriesValues.reduce((total, series) => total + numberValueForSeries(node, datum, series), 0),
    );
    const displayRows =
        node.stack === "percent"
            ? seriesDataRows.map((datum, index) => {
                  const total = totals[index] ?? 0;
                  const normalized: VisualDatum = { [node.encoding.x.field]: datum[node.encoding.x.field] };
                  for (const series of seriesValues) {
                      normalized[series] = total > 0 ? numberValueForSeries(node, datum, series) / total : 0;
                  }
                  return normalized;
              })
            : seriesDataRows;
    const layers = stacked(displayRows);
    const displayTotals = node.stack === "percent" ? categories.map(() => 1) : totals;
    if (node.orientation === "horizontal") {
        renderHorizontalStackedBar(
            context,
            categories,
            seriesValues,
            seriesDataRows,
            layers,
            displayTotals,
            node.stack === "percent",
        );
        return;
    }
    const bounds = verticalBounds(width);
    const categoryScale = scaleBand(categories, [bounds.plotLeft, bounds.plotRight]).padding(0.24);
    const valueScale =
        node.stack === "percent"
            ? scaleLinear([0, 1], [bounds.plotBottom, bounds.plotTop]).nice()
            : createValueScale(node, displayTotals, [bounds.plotBottom, bounds.plotTop]);
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const patterns = createAppearancePatterns(svg);
    const theme = createPlotColorTheme(seriesValues);
    drawVerticalAxes(svg, categoryScale, valueScale, bounds, width);
    const bars = svg
        .append("g")
        .selectAll<SVGGElement, [number, number][]>("g")
        .data(layers)
        .join("g")
        .attr("class", (layer) => `${theme(layer.key).textClass} transition-opacity motion-reduce:transition-none`);
    bars.selectAll<SVGRectElement, StackedMark>("rect")
        .data((layer) => layer.map((range, index) => stackedMark(node, range, categories[index] ?? "", layer.key)))
        .join("rect")
        .attr("x", (item) => categoryScale(item.category) ?? bounds.plotLeft)
        .attr("y", (item) => valueScale(item.range[1]))
        .attr("width", categoryScale.bandwidth())
        .attr("height", (item) => Math.max(1, valueScale(item.range[0]) - valueScale(item.range[1])))
        .attr("rx", 3)
        .attr("fill", (item) => stackedFill(node, item.datum, patterns))
        .attr("fill-opacity", (item) => appearanceOpacity(appearanceFor(node, item.datum)))
        .attr("stroke", "currentColor")
        .attr("stroke-width", (item) => (appearanceFor(node, item.datum) === "solid" ? 0 : 1.5))
        .attr("stroke-dasharray", (item) => appearanceDasharray(appearanceFor(node, item.datum)))
        .attr("data-appearance-value", (item) => appearanceValueFor(node, item.datum))
        .attr("role", "graphics-symbol")
        .attr(
            "aria-label",
            (item) =>
                `${item.category} · ${item.series} · ${formatStackValue(node, numberValueForSeries(node, seriesDataRows[categories.indexOf(item.category)]!, item.series), totals[categories.indexOf(item.category)] ?? 0, locale)}`,
        );
    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => theme(series).backgroundClass,
        onActivate: (series) => bars.classed("opacity-25", (candidate) => candidate.key !== series),
        onClear: () => bars.classed("opacity-25", false),
    });
    const hitAreas = svg
        .append("g")
        .selectAll<SVGRectElement, string>("rect")
        .data(categories)
        .join("rect")
        .attr("x", (category) => categoryScale(category) ?? bounds.plotLeft)
        .attr("y", bounds.plotTop)
        .attr("width", categoryScale.bandwidth())
        .attr("height", bounds.plotBottom - bounds.plotTop)
        .attr("fill", "transparent")
        .attr("class", "pointer-events-all")
        .on("pointerenter", (_event, category) => {
            hitAreas
                .attr("fill", (candidate) => (candidate === category ? PLOT_THEME.muted : "transparent"))
                .attr("fill-opacity", (candidate) => (candidate === category ? 0.35 : 0));
            onReadout(`${category} · ${formatPlotValue(node, totals[categories.indexOf(category)] ?? 0, locale)}`);
        })
        .on("pointerleave", () => {
            hitAreas.attr("fill", "transparent").attr("fill-opacity", 0);
            onReadout(null);
        });
}

function renderHorizontalStackedBar(
    context: PlotRenderContext,
    categories: string[],
    seriesValues: string[],
    seriesDataRows: VisualDatum[],
    layers: Array<Series<VisualDatum, string>>,
    totals: number[],
    isPercent: boolean,
): void {
    const { node, width, locale, onReadout } = context;
    const bounds = horizontalStackedBounds(width);
    const categoryScale = scaleBand(categories, [bounds.plotTop, bounds.plotBottom]).padding(0.24);
    const valueScale = isPercent
        ? scaleLinear([0, 1], [bounds.plotLeft, bounds.plotRight]).nice()
        : createValueScale(node, totals, [bounds.plotLeft, bounds.plotRight]);
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const patterns = createAppearancePatterns(svg);
    const theme = createPlotColorTheme(seriesValues);
    const valueAxis = svg
        .append("g")
        .attr("transform", `translate(0,${bounds.plotTop})`)
        .call(
            axisTop(valueScale)
                .ticks(5)
                .tickSize(-(bounds.plotBottom - bounds.plotTop))
                .tickPadding(8),
        );
    styleValueAxis(valueAxis);
    const categoryAxis = svg
        .append("g")
        .attr("transform", `translate(${bounds.plotLeft},0)`)
        .call(
            axisLeft(categoryScale)
                .tickSize(0)
                .tickPadding(10)
                .tickFormat((value) => String(value).slice(0, width < 480 ? 9 : 16)),
        );
    styleCategoryAxis(categoryAxis);
    renderPlotAnnotations({
        svg,
        node,
        ...bounds,
        valueAxis: "x",
        valuePosition: (value) => valueScale(value),
        categoryPosition: (category) => {
            const position = categoryScale(String(category));
            return position === undefined ? undefined : position + categoryScale.bandwidth() / 2;
        },
    });
    const bars = svg
        .append("g")
        .selectAll<SVGGElement, StackedMark>("g")
        .data(
            layers.flatMap((layer) =>
                layer.map((range, index) => stackedMark(node, range, categories[index] ?? "", layer.key)),
            ),
        )
        .join("g")
        .attr(
            "class",
            (item) => `${theme(item.series).textClass} cursor-pointer transition-opacity motion-reduce:transition-none`,
        );
    bars.append("rect")
        .attr("x", (item) => valueScale(item.range[0]))
        .attr("y", (item) => categoryScale(item.category) ?? bounds.plotTop)
        .attr("width", (item) => Math.max(1, valueScale(item.range[1]) - valueScale(item.range[0])))
        .attr("height", categoryScale.bandwidth())
        .attr("rx", 3)
        .attr("fill", (item) => stackedFill(node, item.datum, patterns))
        .attr("fill-opacity", (item) => appearanceOpacity(appearanceFor(node, item.datum)))
        .attr("stroke", "currentColor")
        .attr("stroke-width", (item) => (appearanceFor(node, item.datum) === "solid" ? 0 : 1.5))
        .attr("stroke-dasharray", (item) => appearanceDasharray(appearanceFor(node, item.datum)))
        .attr("data-appearance-value", (item) => appearanceValueFor(node, item.datum))
        .attr("role", "graphics-symbol")
        .attr(
            "aria-label",
            (item) =>
                `${item.category} · ${item.series} · ${formatStackValue(node, numberValueForSeries(node, seriesDataRows[categories.indexOf(item.category)]!, item.series), totals[categories.indexOf(item.category)] ?? 0, locale)}`,
        );
    bars.on("pointerenter", (_event, item) => {
        bars.classed("opacity-25", (candidate) => candidate.category !== item.category);
        onReadout(
            `${item.category} · ${formatPlotValue(node, totals[categories.indexOf(item.category)] ?? 0, locale)}`,
        );
    }).on("pointerleave", () => {
        bars.classed("opacity-25", false);
        onReadout(null);
    });
    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => theme(series).backgroundClass,
        onActivate: (series) => bars.classed("opacity-25", (candidate) => candidate.series !== series),
        onClear: () => bars.classed("opacity-25", false),
    });
}

function stackedMark(
    node: VisualPlotNode,
    range: SeriesPoint<VisualDatum>,
    category: string,
    series: string,
): StackedMark {
    const datum =
        node.data.find(
            (item) => String(item[node.encoding.x.field]) === category && seriesFor(node, item) === series,
        ) ?? {};
    return { range, category, series, datum };
}

function stackedFill(node: VisualPlotNode, datum: VisualDatum, patterns: AppearancePatterns): string {
    const style = appearanceFor(node, datum);
    if (style === "outline") {
        return "none";
    }
    if (style === "hatched" || style === "dashed") {
        return `url(#${patterns.hatched})`;
    }
    return style === "dotted" ? `url(#${patterns.dotted})` : "currentColor";
}

function formatStackValue(node: VisualPlotNode, value: number, total: number, locale: string): string {
    if (node.stack === "percent") {
        const ratio = total > 0 ? value / total : 0;
        return formatPlotValue(
            { ...node, encoding: { ...node.encoding, y: { ...node.encoding.y, format: { type: "percent" } } } },
            ratio,
            locale,
        );
    }
    return formatPlotValue(node, value, locale);
}

function horizontalStackedBounds(width: number): CartesianBounds {
    return {
        width,
        height: PLOT_HEIGHT,
        plotLeft: width < 480 ? 94 : 132,
        plotRight: width - (width < 480 ? 24 : 34),
        plotTop: 28,
        plotBottom: PLOT_HEIGHT - 42,
    };
}
