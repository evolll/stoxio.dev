import { extent } from "d3-array";
import { scaleLinear, scaleLog, scalePoint, scaleTime } from "d3-scale";
import { curveStepAfter, line } from "d3-shape";
import type { VisualDatum } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "../renderers/plotModel";
import { annotationValues, lineMargin, pointAnnotation, PLOT_HEIGHT, PLOT_WIDTH, unique } from "./shared";
import type { LineGeometry, LinePointGeometry } from "./types";

export function buildLineGeometry(node: VisualPlotNode, width = PLOT_WIDTH): LineGeometry {
    const margin = lineMargin(width);
    const plotRight = width - margin.right;
    const plotBottom = PLOT_HEIGHT - margin.bottom;
    const categoryField = node.encoding.x.field;
    const valueField = node.encoding.y.field;
    const seriesField = node.encoding.series?.field;
    const categories = unique(node.data.map((datum) => String(datum[categoryField])));
    const categoryIsNumeric = node.dimensionKind !== "discrete";
    const seriesValues = unique(node.data.map((datum) => (seriesField ? String(datum[seriesField]) : "")));
    const values = [
        ...node.data.map((datum) => datum[valueField]).filter((value): value is number => typeof value === "number"),
        ...annotationValues(node),
    ];
    const domainValues = node.scale === "log" ? values.filter((value) => value > 0) : values;
    const [minimum = node.scale === "log" ? 1 : 0, maximum = node.scale === "log" ? 10 : 1] =
        node.domain?.value ?? extent(domainValues);
    const span = Math.max(Math.abs(maximum - minimum), Math.abs(maximum) * 0.05, 1);
    const valueScale =
        node.scale === "log"
            ? scaleLog([minimum / Math.pow(10, 0.12), maximum * Math.pow(10, 0.12)], [plotBottom, margin.top]).nice()
            : scaleLinear([minimum - span * 0.12, maximum + span * 0.12], [plotBottom, margin.top]).nice();
    const numericCategories =
        node.dimensionKind === "continuous" ? node.data.map((datum) => datum[categoryField] as number) : [];
    const temporalCategories =
        node.dimensionKind === "temporal" ? node.data.map((datum) => new Date(String(datum[categoryField]))) : [];
    const categoryScale: LineGeometry["categoryScale"] =
        node.dimensionKind === "continuous"
            ? scaleLinear(numericDomain(numericCategories), [margin.left, plotRight]).nice()
            : node.dimensionKind === "temporal"
              ? scaleTime(
                    [
                        new Date(Math.min(...temporalCategories.map((value) => value.getTime()))),
                        new Date(Math.max(...temporalCategories.map((value) => value.getTime()))),
                    ],
                    [margin.left, plotRight],
                ).nice()
              : scalePoint(categories, [margin.left, plotRight]).padding(0.35);
    const categoryPosition = (category: string): number | undefined => {
        if (node.dimensionKind === "discrete") {
            return (categoryScale as ReturnType<typeof scalePoint<string>>)(category);
        }
        if (node.dimensionKind === "temporal") {
            const temporalCategory = new Date(category);
            return Number.isFinite(temporalCategory.getTime())
                ? Number((categoryScale as ReturnType<typeof scaleTime>)(temporalCategory))
                : undefined;
        }
        const numericCategory = Number(category);
        return Number.isFinite(numericCategory)
            ? (categoryScale as ReturnType<typeof scaleLinear<number, number>>)(numericCategory)
            : undefined;
    };
    const pathGenerator = line<LinePointGeometry>()
        .defined((point) => Number.isFinite(point.value))
        .x((point) => point.x)
        .y((point) => point.y);
    if (node.curve === "step") {
        pathGenerator.curve(curveStepAfter);
    }
    const points: LinePointGeometry[] = [];
    const series = seriesValues.map((seriesValue) => {
        const matchingData = node.data.filter(
            (datum) => (seriesField ? String(datum[seriesField]) : "") === seriesValue,
        );
        if (node.dimensionKind !== "discrete") {
            matchingData.sort(
                (left, right) =>
                    dimensionNumber(left[categoryField], node.dimensionKind) -
                    dimensionNumber(right[categoryField], node.dimensionKind),
            );
        }
        const seriesPoints = matchingData.map((datum, index) => {
            const category = String(datum[categoryField]);
            const point = {
                key: `${category}:${seriesValue}:${index}`,
                category,
                series: seriesValue,
                value: datum[valueField] as number,
                datum,
                annotation: pointAnnotation(node, datum),
                x: categoryPosition(category) ?? margin.left,
                y: valueScale(datum[valueField] as number),
            };
            if (Number.isFinite(point.value)) {
                points.push(point);
            }
            return point;
        });
        return {
            key: seriesValue || "value",
            label: seriesValue,
            path: pathGenerator(seriesPoints) ?? "",
            points: seriesPoints,
        };
    });
    return {
        width,
        height: PLOT_HEIGHT,
        plotLeft: margin.left,
        plotRight,
        plotTop: margin.top,
        plotBottom,
        categoryScale,
        categoryPosition,
        categoryIsNumeric,
        dimensionKind: node.dimensionKind,
        valueScale,
        series,
        points,
    };
}

function dimensionNumber(value: VisualDatum[string], kind: VisualPlotNode["dimensionKind"]): number {
    return kind === "temporal" ? Date.parse(String(value)) : Number(value);
}

function numericDomain(values: number[]): [number, number] {
    const minimum = Math.min(...values);
    const maximum = Math.max(...values);
    if (minimum === maximum) {
        return [minimum - 1, maximum + 1];
    }
    return [minimum, maximum];
}

export function nearestLineCategory(geometry: LineGeometry, x: number): string | null {
    let nearest: LinePointGeometry | null = null;
    let distance = Number.POSITIVE_INFINITY;
    for (const point of geometry.points) {
        const candidateDistance = Math.abs(point.x - x);
        if (candidateDistance < distance) {
            distance = candidateDistance;
            nearest = point;
        }
    }
    return nearest?.category ?? null;
}
