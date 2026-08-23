import { extent } from "d3-array";
import {
    scaleLinear,
    scaleLog,
    scalePoint,
    scaleTime,
    type ScaleContinuousNumeric,
    type ScaleLinear,
    type ScalePoint,
    type ScaleTime,
} from "d3-scale";
import { axisBottom, axisLeft } from "d3-axis";
import type { Selection } from "d3-selection";
import type { VisualDatum } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";
import { annotationValues, PLOT_HEIGHT, unique } from "../geometry/shared";
import { styleCategoryAxis, styleValueAxis } from "./svg";

export interface CartesianBounds {
    width: number;
    height: number;
    plotLeft: number;
    plotRight: number;
    plotTop: number;
    plotBottom: number;
}

export interface PointCategoryScale {
    scale: ScalePoint<string> | ScaleLinear<number, number> | ScaleTime<number, number>;
    position: (category: string) => number | undefined;
    numeric: boolean;
}

export function drawVerticalAxes(
    svg: Selection<SVGSVGElement, unknown, null, undefined>,
    categoryScale: PointCategoryScale["scale"],
    valueScale: { (value: number): number },
    bounds: CartesianBounds,
    width: number,
): void {
    const categoryAxis = svg
        .append("g")
        .attr("transform", `translate(0,${bounds.plotBottom})`)
        .call(
            axisBottom(categoryScale as never)
                .tickSize(0)
                .tickPadding(12)
                .tickFormat((value) => {
                    const label =
                        value instanceof Date
                            ? formatTemporalTick(value)
                            : typeof value === "number"
                              ? formatNumericTick(value)
                              : String(value);
                    return label.slice(0, width < 480 ? 7 : 14);
                }),
        );
    styleCategoryAxis(categoryAxis);
    const valueAxis = svg
        .append("g")
        .attr("transform", `translate(${bounds.plotLeft},0)`)
        .call(
            axisLeft(valueScale as never)
                .ticks(5)
                .tickSize(-(bounds.plotRight - bounds.plotLeft))
                .tickPadding(9),
        );
    styleValueAxis(valueAxis);
}

function formatTemporalTick(value: Date): string {
    const year = value.getFullYear();
    const month = String(value.getMonth() + 1).padStart(2, "0");
    return `${year}-${month}`;
}

function formatNumericTick(value: number): string {
    return Number.isInteger(value) ? String(value) : value.toFixed(2);
}

export function verticalBounds(width: number): CartesianBounds {
    return {
        width,
        height: PLOT_HEIGHT,
        plotLeft: width < 480 ? 46 : 58,
        plotRight: width - (width < 480 ? 24 : 32),
        plotTop: 28,
        plotBottom: PLOT_HEIGHT - 50,
    };
}

export function categoryValues(node: VisualPlotNode): string[] {
    const field = node.encoding.x.field;
    const values = unique(node.data.map((datum) => String(datum[field])));
    if (node.dimensionKind === "continuous") {
        values.sort((left, right) => Number(left) - Number(right));
    } else if (node.dimensionKind === "temporal") {
        values.sort((left, right) => Date.parse(left) - Date.parse(right));
    }
    return values;
}

export function seriesValuesFor(node: VisualPlotNode): string[] {
    const field = node.encoding.series?.field;
    return unique(node.data.map((datum) => (field ? String(datum[field]) : "")));
}

export function seriesFor(node: VisualPlotNode, datum: VisualDatum): string {
    return node.encoding.series ? String(datum[node.encoding.series.field]) : "";
}

export function createPointCategoryScale(node: VisualPlotNode, range: [number, number]): PointCategoryScale {
    const field = node.encoding.x.field;
    const categories = categoryValues(node);
    if (node.dimensionKind === "discrete") {
        const scale = scalePoint(categories, range).padding(0.35);
        return { scale, position: (category) => scale(category), numeric: false };
    }
    if (node.dimensionKind === "temporal") {
        const values = node.data.map((datum) => new Date(String(datum[field])));
        const minimum = new Date(Math.min(...values.map((value) => value.getTime())));
        const maximum = new Date(Math.max(...values.map((value) => value.getTime())));
        const scale = scaleTime([minimum, maximum], range).nice();
        return {
            scale,
            position: (category) => {
                const value = new Date(category);
                return Number.isFinite(value.getTime()) ? scale(value) : undefined;
            },
            numeric: true,
        };
    }
    const values = node.data.map((datum) => datum[field] as number);
    const minimum = Math.min(...values);
    const maximum = Math.max(...values);
    const domain: [number, number] = minimum === maximum ? [minimum - 1, maximum + 1] : [minimum, maximum];
    const scale = scaleLinear(domain, range).nice();
    return {
        scale,
        position: (category) => {
            const value = Number(category);
            return Number.isFinite(value) ? scale(value) : undefined;
        },
        numeric: true,
    };
}

export function numberValue(datum: VisualDatum, field: string): number {
    return typeof datum[field] === "number" ? datum[field] : Number.NaN;
}

export function valueDomain(node: VisualPlotNode, values: number[]): [number, number] {
    if (node.domain?.value) {
        return node.domain.value;
    }
    if (node.scale === "log") {
        return positiveDomain([...values, ...annotationValues(node)]);
    }
    const domainValues = [...values, ...annotationValues(node)];
    if (requiresZeroBaseline(node)) {
        domainValues.push(0);
    }
    return numericDomain(domainValues);
}

export function createValueScale(
    node: VisualPlotNode,
    values: number[],
    range: [number, number],
): ScaleContinuousNumeric<number, number> {
    const scale =
        node.scale === "log"
            ? scaleLog(valueDomain(node, values), range)
            : scaleLinear(valueDomain(node, values), range);
    return scale.nice();
}

export function numericDomain(values: number[]): [number, number] {
    const [minimum = 0, maximum = 1] = extent(values.filter(Number.isFinite));
    if (minimum === maximum) {
        return [minimum - 1, maximum + 1];
    }
    return [minimum, maximum];
}

function requiresZeroBaseline(node: VisualPlotNode): boolean {
    return (
        node.mark === "bar" ||
        node.mark === "area" ||
        node.mark === "bullet" ||
        node.mark === "lollipop" ||
        node.mark === "waterfall" ||
        node.mark === "histogram" ||
        node.mark === "quadrant"
    );
}

function positiveDomain(values: number[]): [number, number] {
    const positiveValues = values.filter((value) => Number.isFinite(value) && value > 0);
    const [minimum = 1, maximum = 10] = extent(positiveValues);
    if (minimum === maximum) {
        return [minimum / 10, maximum * 10];
    }
    return [minimum, maximum];
}
