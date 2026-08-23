import type { VisualDataValue, VisualDatum } from "../types";
import type {
    RenderablePlotNode as VisualPlotNode,
    RenderablePointAnnotation as VisualPointAnnotation,
} from "../renderers/plotModel";

export const PLOT_WIDTH = 700;
export const PLOT_HEIGHT = 300;

export interface PlotMargin {
    top: number;
    right: number;
    bottom: number;
    left: number;
}

export function pointAnnotation(node: VisualPlotNode, datum: VisualDatum): VisualPointAnnotation | undefined {
    const categoryField = node.encoding.x.field;
    const seriesField = node.encoding.series?.field;
    return node.annotations.find(
        (annotation): annotation is VisualPointAnnotation =>
            annotation.type === "point" &&
            valuesEqual(datum[categoryField], annotation.x) &&
            (annotation.series === undefined ||
                (seriesField !== undefined && valuesEqual(datum[seriesField], annotation.series))),
    );
}

export function annotationValues(node: VisualPlotNode): number[] {
    return node.annotations.flatMap((annotation) => {
        if (annotation.type === "reference-line") {
            return [annotation.value];
        }
        if (annotation.type === "range") {
            return [annotation.from, annotation.to];
        }
        return [];
    });
}

export function unique(values: string[]): string[] {
    return Array.from(new Set(values));
}

export function truncateLabel(value: string, maxLength: number): string {
    const characters = Array.from(value);
    return characters.length <= maxLength ? value : `${characters.slice(0, maxLength - 1).join("")}...`;
}

export function barMargin(orientation: VisualPlotNode["orientation"], width: number): PlotMargin {
    if (orientation === "horizontal") {
        return width < 480
            ? { top: 28, right: 48, bottom: 24, left: 92 }
            : { top: 28, right: 68, bottom: 24, left: 138 };
    }
    return width < 480 ? { top: 24, right: 16, bottom: 48, left: 42 } : { top: 24, right: 24, bottom: 48, left: 54 };
}

export function lineMargin(width: number): PlotMargin {
    return width < 480 ? { top: 24, right: 76, bottom: 48, left: 42 } : { top: 24, right: 112, bottom: 48, left: 54 };
}

export function valuesEqual(left: VisualDataValue | null | undefined, right: VisualDataValue): boolean {
    return typeof left === typeof right && left === right;
}
