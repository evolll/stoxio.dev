import type {
    VisualDataValue,
    VisualDatum,
    VisualPlotAnnotation,
    VisualPlotLayer,
    VisualPlotLayerFallback,
    VisualPlotMark,
    VisualPlotNode,
} from "../types";
import type { RenderablePlotAnnotation, RenderablePlotNode } from "./plotModel";

const continuousMarks = new Set<VisualPlotMark>(["line", "area", "band-line", "scatter", "bubble", "quadrant"]);
const temporalMarks = new Set<VisualPlotMark>(["line", "area", "band-line", "scatter", "bubble"]);
const verticalMarks = new Set<VisualPlotMark>([
    "line",
    "area",
    "band-line",
    "scatter",
    "bubble",
    "pie",
    "donut",
    "histogram",
    "box",
    "heatmap",
    "quadrant",
    "radar",
]);

export function validPlotLayers(node: VisualPlotNode): VisualPlotLayer[] {
    return node.layers.filter(isPlotLayer);
}

export function compilePlotLayer(node: VisualPlotNode, layer: VisualPlotLayer, data = node.data): RenderablePlotNode {
    const dimensionKind =
        (node.dimension.kind === "continuous" && continuousMarks.has(layer.mark)) ||
        (node.dimension.kind === "temporal" && temporalMarks.has(layer.mark))
            ? node.dimension.kind
            : "discrete";
    const annotations = compileAnnotations(node.annotations, layer.measure.field);
    return {
        type: "plot",
        ...(node.label ? { label: node.label } : {}),
        ...(layer.measure.format?.unit ? { unit: layer.measure.format.unit } : {}),
        mark: layer.mark,
        orientation: plotOrientation(layer.mark, data, node.dimension.field),
        data,
        encoding: {
            x: node.dimension,
            y: layer.measure,
            ...(layer.series ? { series: layer.series } : {}),
            ...(layer.label ? { label: layer.label } : {}),
            ...(layer.size ? { size: layer.size } : {}),
            ...(layer.low ? { low: layer.low } : {}),
            ...(layer.high ? { high: layer.high } : {}),
            ...(layer.q1 ? { q1: layer.q1 } : {}),
            ...(layer.q3 ? { q3: layer.q3 } : {}),
            ...(layer.target ? { target: layer.target } : {}),
            ...(layer.role ? { role: layer.role } : {}),
        },
        ...(layer.quadrantLabels ? { quadrantLabels: layer.quadrantLabels } : {}),
        annotations,
        scale: layer.measure.scale,
        stack: layer.stack,
        curve: layer.curve,
        dimensionKind,
        ...(layer.appearance ? { appearance: layer.appearance } : {}),
        ...(node.measureDomains?.[layer.measure.field]
            ? { domain: { value: node.measureDomains[layer.measure.field] } }
            : {}),
    };
}

export function compileLayeredPlot(
    node: VisualPlotNode,
    layers: VisualPlotLayer[],
    data = node.data,
): RenderablePlotNode {
    const [primary, ...secondary] = layers;
    const compiled = compilePlotLayer(node, primary!, data);
    return {
        ...compiled,
        layers: secondary.map((layer) => ({
            mark: layer.mark,
            y: layer.measure,
            ...(layer.label ? { label: layer.label } : {}),
            ...(layer.low ? { low: layer.low } : {}),
            ...(layer.high ? { high: layer.high } : {}),
            ...(layer.target ? { target: layer.target } : {}),
            ...(layer.role ? { role: layer.role } : {}),
        })),
    };
}

export function canOverlayLayers(layers: VisualPlotLayer[]): boolean {
    return (
        layers.length === 2 &&
        layers.every(
            (layer) => !layer.stack && (layer.mark === "bar" || layer.mark === "line" || layer.mark === "area"),
        )
    );
}

function compileAnnotations(annotations: VisualPlotAnnotation[], measureField: string): RenderablePlotAnnotation[] {
    const compiled: RenderablePlotAnnotation[] = [];
    for (const annotation of annotations) {
        if ("measure" in annotation && annotation.measure && annotation.measure !== measureField) {
            continue;
        }
        const converted = compileAnnotation(annotation);
        if (converted) {
            compiled.push(converted);
        }
    }
    return compiled;
}

function compileAnnotation(annotation: VisualPlotAnnotation): RenderablePlotAnnotation | null {
    const common = { ...(annotation.label ? { label: annotation.label } : {}), tone: annotation.tone };
    switch (annotation.type) {
        case "point":
            return {
                type: "point",
                x: annotation.at,
                ...(annotation.series === undefined ? {} : { series: annotation.series }),
                ...common,
            };
        case "reference":
            return { type: "reference-line", value: annotation.value, ...common };
        case "measure-range":
            return { type: "range", from: annotation.from, to: annotation.to, ...common };
        case "event":
            return { type: "event", x: annotation.at, ...common };
        case "interval":
            return { type: "interval", from: annotation.from, to: annotation.to, ...common };
    }
}

function isPlotLayer(layer: VisualPlotLayer | VisualPlotLayerFallback): layer is VisualPlotLayer {
    return !("fallback" in layer);
}

function plotOrientation(mark: VisualPlotMark, data: VisualDatum[], dimensionField: string): "horizontal" | "vertical" {
    if (verticalMarks.has(mark)) {
        return "vertical";
    }
    const hasLongCategory = data.some((datum) => String(datum[dimensionField]).length > 12);
    return data.length > 4 || hasLongCategory ? "horizontal" : "vertical";
}

export function dimensionKey(value: VisualDataValue | null): string {
    return value === null ? "" : String(value);
}
