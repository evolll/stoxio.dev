import { formatVisualValue } from "../formats";
import type { BarMarkGeometry, LinePointGeometry } from "../geometry/types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";

export function formatPlotValue(node: VisualPlotNode, value: number, locale: string): string {
    return formatVisualValue(value, node.encoding.y.format, locale);
}

export function formatMarkReadout(
    node: VisualPlotNode,
    mark: BarMarkGeometry | LinePointGeometry,
    locale: string,
): string {
    const series = mark.series ? ` · ${mark.series}` : "";
    return `${mark.category}${series} · ${formatPlotValue(node, mark.value, locale)}`;
}

export function formatBarLabel(node: VisualPlotNode, mark: BarMarkGeometry, locale: string): string {
    const labelChannel = node.encoding.label;
    if (!labelChannel) {
        return formatPlotValue(node, mark.value, locale);
    }
    const value = mark.datum[labelChannel.field];
    return value === null ? "" : formatVisualValue(value, labelChannel.format, locale);
}

export function formatLineReadout(
    node: VisualPlotNode,
    category: string,
    points: LinePointGeometry[],
    locale: string,
): string {
    const values = points
        .map((point) => {
            const series = point.series ? `${point.series} ` : "";
            return `${series}${formatPlotValue(node, point.value, locale)}`;
        })
        .join(" · ");
    return `${category} · ${values}`;
}
