import type {
    VisualAppearance,
    VisualDataValue,
    VisualDatum,
    VisualDimensionKind,
    VisualEncodingChannel,
    VisualPlotCurve,
    VisualPlotMark,
    VisualPlotMeasure,
    VisualPlotScale,
    VisualPlotStack,
    VisualQuadrantLabels,
    VisualTone,
} from "../types";

export interface RenderablePlotEncoding {
    x: VisualEncodingChannel;
    y: VisualPlotMeasure;
    series?: VisualEncodingChannel;
    label?: VisualEncodingChannel;
    size?: VisualEncodingChannel;
    low?: VisualEncodingChannel;
    high?: VisualEncodingChannel;
    q1?: VisualEncodingChannel;
    q3?: VisualEncodingChannel;
    target?: VisualEncodingChannel;
    role?: VisualEncodingChannel;
}

interface RenderableAnnotationBase {
    label?: string;
    tone: VisualTone;
}

export interface RenderablePointAnnotation extends RenderableAnnotationBase {
    type: "point";
    x: VisualDataValue;
    series?: VisualDataValue;
}

export interface RenderableReferenceAnnotation extends RenderableAnnotationBase {
    type: "reference-line";
    value: number;
}

export interface RenderableRangeAnnotation extends RenderableAnnotationBase {
    type: "range";
    from: number;
    to: number;
}

export interface RenderableEventAnnotation extends RenderableAnnotationBase {
    type: "event";
    x: VisualDataValue;
}

export interface RenderableIntervalAnnotation extends RenderableAnnotationBase {
    type: "interval";
    from: VisualDataValue;
    to: VisualDataValue;
}

export type RenderablePlotAnnotation =
    | RenderablePointAnnotation
    | RenderableReferenceAnnotation
    | RenderableRangeAnnotation
    | RenderableEventAnnotation
    | RenderableIntervalAnnotation;

export interface RenderablePlotLayer {
    mark: VisualPlotMark;
    y: VisualPlotMeasure;
    label?: VisualEncodingChannel;
    low?: VisualEncodingChannel;
    high?: VisualEncodingChannel;
    target?: VisualEncodingChannel;
    role?: VisualEncodingChannel;
}

export interface RenderablePlotNode {
    type: "plot";
    label?: string;
    unit?: string;
    mark: VisualPlotMark;
    orientation: "horizontal" | "vertical";
    data: VisualDatum[];
    encoding: RenderablePlotEncoding;
    quadrantLabels?: VisualQuadrantLabels;
    annotations: RenderablePlotAnnotation[];
    scale: VisualPlotScale;
    stack?: VisualPlotStack;
    curve: VisualPlotCurve;
    dimensionKind: VisualDimensionKind;
    appearance?: VisualAppearance;
    layers?: RenderablePlotLayer[];
    domain?: { value?: [number, number] };
}
