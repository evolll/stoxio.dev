import { axisBottom, axisLeft } from "d3-axis";
import { scaleSqrt } from "d3-scale";
import type { Selection } from "d3-selection";
import type { VisualDatum, VisualQuadrantLabels } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";
import { PLOT_HEIGHT } from "../geometry/shared";
import { renderPlotAnnotations } from "./annotations";
import { formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import {
    createPointCategoryScale,
    createValueScale,
    numericDomain,
    numberValue,
    seriesFor,
    seriesValuesFor,
    verticalBounds,
    type CartesianBounds,
} from "./plotHelpers";
import { createPlotSvg, styleCategoryAxis, styleValueAxis } from "./svg";
import { createPlotColorTheme, PLOT_THEME } from "./theme";
import type { PlotRenderContext } from "./types";
import { appearanceDasharray, appearanceFor, appearanceOpacity, appearanceValueFor } from "./appearance";

export function renderScatter(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const bounds = verticalBounds(width);
    const xScale = createPointCategoryScale(node, [bounds.plotLeft, bounds.plotRight]);
    const yScale = createValueScale(
        node,
        node.data.map((datum) => numberValue(datum, node.encoding.y.field)),
        [bounds.plotBottom, bounds.plotTop],
    );
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const seriesValues = seriesValuesFor(node);
    const seriesTheme = createPlotColorTheme(seriesValues);
    if (node.mark === "quadrant") {
        renderQuadrantGuides(svg, bounds, xScale.scale as never, yScale, node.quadrantLabels);
    }
    const sizeScale = node.encoding.size
        ? scaleSqrt(numericDomain(node.data.map((datum) => numberValue(datum, node.encoding.size!.field))), [4, 16])
        : () => 5;
    const xAxis = svg
        .append("g")
        .attr("transform", `translate(0,${bounds.plotBottom})`)
        .call(
            axisBottom(xScale.scale as never)
                .ticks(6)
                .tickPadding(10),
        );
    styleCategoryAxis(xAxis);
    const yAxis = svg
        .append("g")
        .attr("transform", `translate(${bounds.plotLeft},0)`)
        .call(
            axisLeft(yScale)
                .ticks(5)
                .tickSize(-(bounds.plotRight - bounds.plotLeft))
                .tickPadding(9),
        );
    styleValueAxis(yAxis);
    renderPlotAnnotations({
        svg,
        node,
        ...bounds,
        valueAxis: "y",
        valuePosition: (value) => yScale(value),
        categoryPosition: (category) => xScale.position(String(category)),
    });
    const points = svg
        .append("g")
        .selectAll<SVGCircleElement, VisualDatum>("circle")
        .data(node.data)
        .join("circle")
        .attr("cx", (datum) => xScale.position(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .attr("cy", (datum) => yScale(numberValue(datum, node.encoding.y.field)))
        .attr("r", (datum) => (node.encoding.size ? sizeScale(numberValue(datum, node.encoding.size.field)) : 5))
        .attr(
            "class",
            (datum) =>
                `${seriesTheme(seriesFor(node, datum)).textClass} cursor-pointer transition-opacity motion-reduce:transition-none`,
        )
        .attr("fill", (datum) => (appearanceFor(node, datum) === "outline" ? "none" : "currentColor"))
        .attr("fill-opacity", (datum) => 0.72 * appearanceOpacity(appearanceFor(node, datum)))
        .attr("stroke", (datum) => (appearanceFor(node, datum) === "solid" ? PLOT_THEME.background : "currentColor"))
        .attr("stroke-width", (datum) => (appearanceFor(node, datum) === "solid" ? 1.5 : 2))
        .attr("stroke-dasharray", (datum) => appearanceDasharray(appearanceFor(node, datum)))
        .attr("data-appearance-value", (datum) => appearanceValueFor(node, datum))
        .attr("role", "graphics-symbol")
        .attr("aria-label", (datum) => scatterReadout(node, datum, locale));
    const pointLabels = svg
        .append("g")
        .attr("aria-hidden", "true")
        .attr("class", "pointer-events-none")
        .selectAll<SVGTextElement, VisualDatum>("text")
        .data(node.mark === "quadrant" || node.encoding.label ? node.data : [])
        .join("text")
        .attr("x", (datum) => (xScale.position(String(datum[node.encoding.x.field])) ?? bounds.plotLeft) + 7)
        .attr("y", (datum) => yScale(numberValue(datum, node.encoding.y.field)) - 7)
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("class", "fill-foreground transition-opacity motion-reduce:transition-none")
        .text((datum) =>
            String(datum[node.encoding.label?.field ?? node.encoding.series?.field ?? node.encoding.x.field]),
        );
    const baseRadius = (datum: VisualDatum): number =>
        node.encoding.size ? sizeScale(numberValue(datum, node.encoding.size.field)) : 5;
    const activate = (datum: VisualDatum): void => {
        points.classed("opacity-25", (candidate) => candidate !== datum);
        pointLabels.classed("opacity-25", (candidate) => candidate !== datum);
        points.filter((candidate) => candidate === datum).attr("r", baseRadius(datum) + 3);
        onReadout(scatterReadout(node, datum, locale));
    };
    const clear = (): void => {
        points.classed("opacity-25", false);
        pointLabels.classed("opacity-25", false);
        points.attr("r", baseRadius);
        onReadout(null);
    };
    points.on("pointerenter", (_event, datum) => activate(datum)).on("pointerleave", clear);
    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => seriesTheme(series).backgroundClass,
        onActivate: (series) => {
            points.classed("opacity-25", (datum) => seriesFor(node, datum) !== series);
            pointLabels.classed("opacity-25", (datum) => seriesFor(node, datum) !== series);
        },
        onClear: clear,
    });
}

function renderQuadrantGuides(
    svg: Selection<SVGSVGElement, unknown, null, undefined>,
    bounds: CartesianBounds,
    xScale: { (value: number): number; domain(): number[] },
    yScale: { (value: number): number; domain(): number[] },
    labels?: VisualQuadrantLabels,
): void {
    const [xMinimum = 0, xMaximum = 1] = xScale.domain();
    const [yMinimum = 0, yMaximum = 1] = yScale.domain();
    const xSplit = xScale((xMinimum + xMaximum) / 2);
    const ySplit = yScale((yMinimum + yMaximum) / 2);
    const layer = svg.append("g").attr("aria-hidden", "true").attr("class", "pointer-events-none");
    const regions = [
        {
            x: bounds.plotLeft,
            y: bounds.plotTop,
            width: xSplit - bounds.plotLeft,
            height: ySplit - bounds.plotTop,
            tone: "fill-chart-2",
            opacity: 0.035,
        },
        {
            x: xSplit,
            y: bounds.plotTop,
            width: bounds.plotRight - xSplit,
            height: ySplit - bounds.plotTop,
            tone: "fill-chart-3",
            opacity: 0.04,
        },
        {
            x: bounds.plotLeft,
            y: ySplit,
            width: xSplit - bounds.plotLeft,
            height: bounds.plotBottom - ySplit,
            tone: "fill-chart-4",
            opacity: 0.035,
        },
        {
            x: xSplit,
            y: ySplit,
            width: bounds.plotRight - xSplit,
            height: bounds.plotBottom - ySplit,
            tone: "fill-chart-5",
            opacity: 0.035,
        },
    ];
    layer
        .selectAll<SVGRectElement, (typeof regions)[number]>("rect")
        .data(regions)
        .join("rect")
        .attr("x", (region) => region.x)
        .attr("y", (region) => region.y)
        .attr("width", (region) => Math.max(0, region.width))
        .attr("height", (region) => Math.max(0, region.height))
        .attr("class", (region) => region.tone)
        .attr("fill-opacity", (region) => region.opacity);
    layer
        .append("line")
        .attr("x1", xSplit)
        .attr("x2", xSplit)
        .attr("y1", bounds.plotTop)
        .attr("y2", bounds.plotBottom)
        .attr("stroke-dasharray", "4 4")
        .attr("class", "stroke-border stroke-[1.5]");
    layer
        .append("line")
        .attr("x1", bounds.plotLeft)
        .attr("x2", bounds.plotRight)
        .attr("y1", ySplit)
        .attr("y2", ySplit)
        .attr("stroke-dasharray", "4 4")
        .attr("class", "stroke-border stroke-[1.5]");
    if (!labels) {
        return;
    }
    const labelItems = [
        { text: labels.topLeft, x: bounds.plotLeft + 8, y: bounds.plotTop + 16, anchor: "start" as const },
        { text: labels.topRight, x: bounds.plotRight - 8, y: bounds.plotTop + 16, anchor: "end" as const },
        { text: labels.bottomLeft, x: bounds.plotLeft + 8, y: bounds.plotBottom - 8, anchor: "start" as const },
        { text: labels.bottomRight, x: bounds.plotRight - 8, y: bounds.plotBottom - 8, anchor: "end" as const },
    ];
    layer
        .selectAll<SVGTextElement, (typeof labelItems)[number]>("text")
        .data(labelItems)
        .join("text")
        .attr("x", (label) => label.x)
        .attr("y", (label) => label.y)
        .attr("text-anchor", (label) => label.anchor)
        .attr("font-family", "inherit")
        .attr("font-size", 10)
        .attr("font-weight", 600)
        .attr("class", "fill-muted-foreground")
        .attr("fill-opacity", 0.8)
        .text((label) => label.text);
}

function scatterReadout(node: VisualPlotNode, datum: VisualDatum, locale: string): string {
    const dimensionValue = datum[node.encoding.x.field];
    const x =
        dimensionValue === null
            ? ""
            : typeof dimensionValue === "number"
              ? formatPlotValue(
                    { ...node, encoding: { ...node.encoding, y: { ...node.encoding.x, scale: "linear" } } },
                    dimensionValue,
                    locale,
                )
              : dimensionValue;
    const y = formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale);
    const series = seriesFor(node, datum);
    return `${x} · ${series ? `${series} · ` : ""}${y}`;
}
