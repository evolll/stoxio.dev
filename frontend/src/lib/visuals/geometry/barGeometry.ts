import { extent } from "d3-array";
import { scaleBand, scaleLinear } from "d3-scale";
import type { RenderablePlotNode as VisualPlotNode } from "../renderers/plotModel";
import { annotationValues, barMargin, pointAnnotation, PLOT_HEIGHT, PLOT_WIDTH, unique } from "./shared";
import type { BarGeometry } from "./types";

export function buildBarGeometry(node: VisualPlotNode, width = PLOT_WIDTH): BarGeometry {
    const margin = barMargin(node.orientation, width);
    const plotRight = width - margin.right;
    const plotBottom = PLOT_HEIGHT - margin.bottom;
    const categoryField = node.encoding.x.field;
    const valueField = node.encoding.y.field;
    const seriesField = node.encoding.series?.field;
    const categories = unique(node.data.map((datum) => String(datum[categoryField])));
    const seriesValues = unique(node.data.map((datum) => (seriesField ? String(datum[seriesField]) : "")));
    const values = [...node.data.map((datum) => datum[valueField] as number), ...annotationValues(node)];
    const [minimum = 0, maximum = 0] = extent(values);
    const domainMinimum = Math.min(0, minimum);
    const domainMaximum = Math.max(0, maximum);
    const safeMaximum = domainMaximum === domainMinimum ? domainMaximum + 1 : domainMaximum;

    if (node.orientation === "horizontal") {
        const categoryScale = scaleBand(categories, [margin.top, plotBottom]).padding(0.2);
        const seriesScale = scaleBand(seriesValues, [0, categoryScale.bandwidth()]).padding(0.12);
        const valueScale = scaleLinear([domainMinimum, safeMaximum], [margin.left, plotRight]).nice();
        const baseline = valueScale(0);
        const marks = node.data.map((datum, index) => {
            const category = String(datum[categoryField]);
            const series = seriesField ? String(datum[seriesField]) : "";
            const value = datum[valueField] as number;
            const y = (categoryScale(category) ?? margin.top) + (seriesScale(series) ?? 0);
            const end = valueScale(value);
            return {
                key: `${category}:${series}:${index}`,
                category,
                series,
                value,
                datum,
                annotation: pointAnnotation(node, datum),
                x: Math.min(baseline, end),
                y,
                width: Math.max(1, Math.abs(end - baseline)),
                height: seriesScale.bandwidth(),
                hitX: margin.left,
                hitY: y,
                hitWidth: plotRight - margin.left,
                hitHeight: seriesScale.bandwidth(),
            };
        });
        return {
            width,
            height: PLOT_HEIGHT,
            orientation: node.orientation,
            plotLeft: margin.left,
            plotRight,
            plotTop: margin.top,
            plotBottom,
            categoryScale,
            valueScale,
            marks,
        };
    }

    const categoryScale = scaleBand(categories, [margin.left, plotRight]).padding(0.2);
    const seriesScale = scaleBand(seriesValues, [0, categoryScale.bandwidth()]).padding(0.12);
    const valueScale = scaleLinear([domainMinimum, safeMaximum], [plotBottom, margin.top]).nice();
    const baseline = valueScale(0);
    const marks = node.data.map((datum, index) => {
        const category = String(datum[categoryField]);
        const series = seriesField ? String(datum[seriesField]) : "";
        const value = datum[valueField] as number;
        const x = (categoryScale(category) ?? margin.left) + (seriesScale(series) ?? 0);
        const end = valueScale(value);
        return {
            key: `${category}:${series}:${index}`,
            category,
            series,
            value,
            datum,
            annotation: pointAnnotation(node, datum),
            x,
            y: Math.min(baseline, end),
            width: seriesScale.bandwidth(),
            height: Math.max(1, Math.abs(end - baseline)),
            hitX: x,
            hitY: margin.top,
            hitWidth: seriesScale.bandwidth(),
            hitHeight: plotBottom - margin.top,
        };
    });
    return {
        width,
        height: PLOT_HEIGHT,
        orientation: node.orientation,
        plotLeft: margin.left,
        plotRight,
        plotTop: margin.top,
        plotBottom,
        categoryScale,
        valueScale,
        marks,
    };
}
