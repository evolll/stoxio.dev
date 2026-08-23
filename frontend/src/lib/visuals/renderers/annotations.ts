import type { Selection } from "d3-selection";
import type { VisualDataValue } from "../types";
import type {
    RenderablePlotNode as VisualPlotNode,
    RenderablePointAnnotation as VisualPointAnnotation,
} from "./plotModel";
import type { PlotBounds } from "../geometry/types";
import type { PlotSvg } from "./svg";
import { plotAnnotationTheme } from "./theme";

interface PlotAnnotationContext extends PlotBounds {
    svg: PlotSvg;
    node: VisualPlotNode;
    valueAxis: "x" | "y";
    valuePosition: (value: number) => number;
    categoryPosition: (category: VisualDataValue) => number | undefined;
}

interface PointAnnotationGeometry {
    annotation?: VisualPointAnnotation;
    x: number;
    y: number;
}

interface PointAnnotationLabelOptions<Point extends PointAnnotationGeometry> {
    x: (point: Point) => number;
    y: (point: Point) => number;
    textAnchor?: "start" | "middle" | "end";
}

type AnnotationLayer = Selection<SVGGElement, unknown, null, undefined>;

export function renderPlotAnnotations(context: PlotAnnotationContext): void {
    const { svg, node } = context;
    const layer = svg.append("g").attr("aria-hidden", "true").attr("class", "pointer-events-none");

    for (const annotation of node.annotations) {
        if (annotation.type === "range") {
            renderRange(layer, context, annotation);
        } else if (annotation.type === "interval") {
            renderInterval(layer, context, annotation);
        }
    }
    for (const annotation of node.annotations) {
        if (annotation.type === "reference-line") {
            renderReferenceLine(layer, context, annotation);
        } else if (annotation.type === "event") {
            renderEvent(layer, context, annotation);
        }
    }
}

function renderInterval(
    layer: AnnotationLayer,
    context: PlotAnnotationContext,
    annotation: Extract<VisualPlotNode["annotations"][number], { type: "interval" }>,
): void {
    const from = context.categoryPosition(annotation.from);
    const to = context.categoryPosition(annotation.to);
    if (from === undefined || to === undefined) {
        return;
    }
    const start = Math.min(from, to);
    const end = Math.max(from, to);
    const theme = plotAnnotationTheme(annotation.tone);
    const isHorizontalCategoryAxis = context.valueAxis === "y";
    layer
        .append("rect")
        .attr("x", isHorizontalCategoryAxis ? start : context.plotLeft)
        .attr("y", isHorizontalCategoryAxis ? context.plotTop : start)
        .attr("width", isHorizontalCategoryAxis ? end - start : context.plotRight - context.plotLeft)
        .attr("height", isHorizontalCategoryAxis ? context.plotBottom - context.plotTop : end - start)
        .attr("rx", 4)
        .attr("class", theme.surfaceClass);
    if (annotation.label) {
        appendLabel(
            layer,
            annotation.label,
            isHorizontalCategoryAxis ? start + 6 : context.plotLeft + 6,
            isHorizontalCategoryAxis ? context.plotTop + 13 : start + 13,
            theme.fillClass,
            "start",
        );
    }
}

export function renderPointAnnotationLabels<Point extends PointAnnotationGeometry>(
    svg: PlotSvg,
    points: Point[],
    options: PointAnnotationLabelOptions<Point>,
): void {
    const annotatedPoints = points.filter((point) => point.annotation?.label);
    svg.append("g")
        .attr("aria-hidden", "true")
        .attr("class", "pointer-events-none")
        .selectAll<SVGTextElement, Point>("text")
        .data(annotatedPoints)
        .join("text")
        .attr("x", options.x)
        .attr("y", options.y)
        .attr("text-anchor", options.textAnchor ?? "start")
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("font-weight", 600)
        .attr("class", (point) => plotAnnotationTheme(point.annotation!.tone).fillClass)
        .text((point) => point.annotation!.label ?? "");
}

function renderReferenceLine(
    layer: AnnotationLayer,
    context: PlotAnnotationContext,
    annotation: Extract<VisualPlotNode["annotations"][number], { type: "reference-line" }>,
): void {
    const position = context.valuePosition(annotation.value);
    const theme = plotAnnotationTheme(annotation.tone);
    const isHorizontalValueAxis = context.valueAxis === "x";
    layer
        .append("line")
        .attr("x1", isHorizontalValueAxis ? position : context.plotLeft)
        .attr("x2", isHorizontalValueAxis ? position : context.plotRight)
        .attr("y1", isHorizontalValueAxis ? context.plotTop : position)
        .attr("y2", isHorizontalValueAxis ? context.plotBottom : position)
        .attr("stroke-dasharray", "5 4")
        .attr("class", `${theme.strokeClass} stroke-[1.5]`);
    if (annotation.label) {
        appendLabel(
            layer,
            annotation.label,
            isHorizontalValueAxis ? position + 6 : context.plotRight - 4,
            isHorizontalValueAxis ? context.plotTop + 12 : position - 6,
            theme.fillClass,
            isHorizontalValueAxis ? "start" : "end",
        );
    }
}

function renderRange(
    layer: AnnotationLayer,
    context: PlotAnnotationContext,
    annotation: Extract<VisualPlotNode["annotations"][number], { type: "range" }>,
): void {
    const from = context.valuePosition(annotation.from);
    const to = context.valuePosition(annotation.to);
    const start = Math.min(from, to);
    const end = Math.max(from, to);
    const theme = plotAnnotationTheme(annotation.tone);
    const isHorizontalValueAxis = context.valueAxis === "x";
    layer
        .append("rect")
        .attr("x", isHorizontalValueAxis ? start : context.plotLeft)
        .attr("y", isHorizontalValueAxis ? context.plotTop : start)
        .attr("width", isHorizontalValueAxis ? end - start : context.plotRight - context.plotLeft)
        .attr("height", isHorizontalValueAxis ? context.plotBottom - context.plotTop : end - start)
        .attr("rx", 4)
        .attr("class", theme.surfaceClass);
    if (annotation.label) {
        appendLabel(
            layer,
            annotation.label,
            isHorizontalValueAxis ? (start + end) / 2 : context.plotLeft + 6,
            isHorizontalValueAxis ? context.plotTop + 12 : start + 13,
            theme.fillClass,
            isHorizontalValueAxis ? "middle" : "start",
        );
    }
}

function renderEvent(
    layer: AnnotationLayer,
    context: PlotAnnotationContext,
    annotation: Extract<VisualPlotNode["annotations"][number], { type: "event" }>,
): void {
    const position = context.categoryPosition(annotation.x);
    if (position === undefined) {
        return;
    }
    const theme = plotAnnotationTheme(annotation.tone);
    const isHorizontalCategoryAxis = context.valueAxis === "y";
    layer
        .append("line")
        .attr("x1", isHorizontalCategoryAxis ? position : context.plotLeft)
        .attr("x2", isHorizontalCategoryAxis ? position : context.plotRight)
        .attr("y1", isHorizontalCategoryAxis ? context.plotTop : position)
        .attr("y2", isHorizontalCategoryAxis ? context.plotBottom : position)
        .attr("stroke-dasharray", "2 4")
        .attr("class", `${theme.strokeClass} stroke-[1.5]`);
    if (annotation.label) {
        appendLabel(
            layer,
            annotation.label,
            isHorizontalCategoryAxis ? position + 5 : context.plotRight - 4,
            isHorizontalCategoryAxis ? context.plotTop + 12 : position - 6,
            theme.fillClass,
            isHorizontalCategoryAxis ? "start" : "end",
        );
    }
}

function appendLabel(
    layer: AnnotationLayer,
    label: string,
    x: number,
    y: number,
    fillClass: string,
    textAnchor: "start" | "middle" | "end",
): void {
    layer
        .append("text")
        .attr("x", x)
        .attr("y", y)
        .attr("text-anchor", textAnchor)
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("font-weight", 600)
        .attr("class", fillClass)
        .text(label);
}
