import type { VisualDatum } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";
import { categoryValues, numberValue, seriesFor } from "./plotHelpers";

export function seriesData(node: VisualPlotNode, series: string): VisualDatum[] {
    const data = node.data.filter((datum) => seriesFor(node, datum) === series);
    const categoryField = node.encoding.x.field;
    const order = new Map(categoryValues(node).map((category, index) => [category, index]));
    return data.sort(
        (left, right) => (order.get(String(left[categoryField])) ?? 0) - (order.get(String(right[categoryField])) ?? 0),
    );
}

export function numberValueForSeries(node: VisualPlotNode, datum: VisualDatum, series: string): number {
    if (datum[series] !== undefined) {
        return numberValue(datum, series);
    }
    const field = node.encoding.series?.field;
    if (field && String(datum[field]) !== series) {
        return 0;
    }
    return numberValue(datum, node.encoding.y.field);
}

export function angleFor(index: number, count: number): number {
    return -Math.PI / 2 + (index * Math.PI * 2) / Math.max(count, 1);
}
