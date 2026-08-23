export type VisualTone = "neutral" | "primary" | "info" | "success" | "warning" | "danger";
export type VisualEmphasis = "normal" | "strong";
export type VisualGroupStrategy = "auto" | "flow" | "compare" | "focus" | "matrix";
export type VisualPlotMark =
    | "bar"
    | "line"
    | "area"
    | "band-line"
    | "scatter"
    | "bubble"
    | "pie"
    | "donut"
    | "waterfall"
    | "range-bar"
    | "dumbbell"
    | "lollipop"
    | "bullet"
    | "histogram"
    | "box"
    | "heatmap"
    | "quadrant"
    | "funnel"
    | "radar";
export type VisualFormatType = "number" | "percent" | "compact";
export interface VisualFormat {
    type: VisualFormatType;
    unit?: string;
    precision?: number;
}
export type VisualDimensionKind = "discrete" | "continuous" | "temporal";
export type VisualPlotScale = "linear" | "log";
export type VisualPlotStack = "absolute" | "percent";
export type VisualPlotCurve = "linear" | "step";
export type VisualAppearanceStyle = "solid" | "dashed" | "dotted" | "muted" | "hatched" | "outline";

export interface VisualHeader {
    title: string;
    subtitle?: string;
}

export interface VisualDirective {
    type: "visual";
    header?: VisualHeader;
    footer?: string;
    body: VisualNode;
}

export type VisualNode =
    | VisualGroupNode
    | VisualFallbackNode
    | VisualMetricNode
    | VisualListNode
    | VisualMarkdownNode
    | VisualCalloutNode
    | VisualEvidenceNode
    | VisualTimelineNode
    | VisualStepsNode
    | VisualPlotNode
    | VisualSankeyNode
    | VisualSunburstNode
    | VisualChordNode
    | VisualNetworkNode
    | VisualParallelNode
    | VisualFlowNode
    | VisualIntervalFlowNode
    | VisualHierarchyNode
    | VisualTableNode;

export interface VisualGroupNode {
    type: "group";
    strategy: VisualGroupStrategy;
    children: VisualNode[];
}

/** Renderer-owned placeholder for a child that cannot be displayed safely. */
export interface VisualFallbackNode {
    type: "fallback";
    title?: string;
}

export interface VisualMetricNode {
    type: "metric";
    label: string;
    value: string;
    unit?: string;
    detail?: string;
    tone: VisualTone;
    emphasis: VisualEmphasis;
}

export interface VisualListItem {
    label: string;
    detail?: string;
    value?: string;
    tone: VisualTone;
}

export interface VisualListNode {
    type: "list";
    label?: string;
    marker: "bullet" | "check" | "rank" | "none";
    items: VisualListItem[];
}

export interface VisualMarkdownNode {
    type: "markdown";
    content: string;
}

export interface VisualCalloutNode {
    type: "callout";
    label: string;
    detail: string;
    tone: VisualTone;
}

export interface VisualEvidenceItem {
    basis: string;
    fact: string;
    interpretation?: string;
    strength: "strong" | "moderate" | "weak" | "open";
}

export interface VisualEvidenceNode {
    type: "evidence";
    label?: string;
    items: VisualEvidenceItem[];
}

export interface VisualTimelineItem {
    time: string;
    title: string;
    detail?: string;
    tag?: string;
}

export interface VisualTimelineNode {
    type: "timeline";
    label?: string;
    items: VisualTimelineItem[];
}

export interface VisualStepItem {
    title: string;
    detail?: string;
    status?: "done" | "active" | "pending";
}

export interface VisualStepsNode {
    type: "steps";
    label?: string;
    current?: number;
    items: VisualStepItem[];
}

export type VisualDataValue = string | number;
export type VisualPlotDataValue = VisualDataValue | null;
export type VisualDatum = Record<string, VisualPlotDataValue>;

export interface VisualEncodingChannel {
    field: string;
    format?: VisualFormat;
    label?: string;
}

export interface VisualPlotDimension extends VisualEncodingChannel {
    kind: VisualDimensionKind;
}

export interface VisualPlotMeasure extends VisualEncodingChannel {
    scale: VisualPlotScale;
}

export interface VisualPlotLayer {
    mark: VisualPlotMark;
    measure: VisualPlotMeasure;
    series?: VisualEncodingChannel;
    label?: VisualEncodingChannel;
    appearance?: VisualAppearance;
    size?: VisualEncodingChannel;
    low?: VisualEncodingChannel;
    high?: VisualEncodingChannel;
    q1?: VisualEncodingChannel;
    q3?: VisualEncodingChannel;
    target?: VisualEncodingChannel;
    role?: VisualEncodingChannel;
    stack?: VisualPlotStack;
    curve: VisualPlotCurve;
    quadrantLabels?: VisualQuadrantLabels;
}

export interface VisualAppearanceMapping {
    field: string;
    styles: Record<string, VisualAppearanceStyle>;
}

export type VisualAppearance = VisualAppearanceStyle | VisualAppearanceMapping;

/** Parser-owned placeholder that keeps valid sibling layers renderable. */
export interface VisualPlotLayerFallback {
    fallback: true;
    label?: string;
}

export type VisualPlotAnnotation =
    | VisualPointAnnotation
    | VisualReferenceLineAnnotation
    | VisualRangeAnnotation
    | VisualEventAnnotation
    | VisualIntervalAnnotation;

interface VisualAnnotationBase {
    label?: string;
    tone: VisualTone;
}

export interface VisualPointAnnotation extends VisualAnnotationBase {
    type: "point";
    at: VisualDataValue;
    measure?: string;
    series?: VisualDataValue;
}

export interface VisualReferenceLineAnnotation extends VisualAnnotationBase {
    type: "reference";
    value: number;
    measure?: string;
}

export interface VisualRangeAnnotation extends VisualAnnotationBase {
    type: "measure-range";
    from: number;
    to: number;
    measure?: string;
}

export interface VisualEventAnnotation extends VisualAnnotationBase {
    type: "event";
    at: VisualDataValue;
}

export interface VisualIntervalAnnotation extends VisualAnnotationBase {
    type: "interval";
    from: VisualDataValue;
    to: VisualDataValue;
}

export interface VisualPlotFacet {
    field: string;
    label?: string;
    scales: "shared" | "independent";
}

export interface VisualPlotNode {
    type: "plot";
    label?: string;
    data: VisualDatum[];
    dimension: VisualPlotDimension;
    layers: Array<VisualPlotLayer | VisualPlotLayerFallback>;
    annotations: VisualPlotAnnotation[];
    facet?: VisualPlotFacet;
    /** Renderer-owned domains used by faceted plots. */
    measureDomains?: Record<string, [number, number]>;
}

export interface VisualQuadrantLabels {
    topLeft: string;
    topRight: string;
    bottomLeft: string;
    bottomRight: string;
}

export interface VisualFlowNodeItem {
    label: string;
    detail?: string;
    tone: VisualTone;
}

export interface VisualFlowEdge {
    from: string;
    to: string;
    label?: string;
    value?: number;
    tone: VisualTone;
    relation?: string;
}

export interface VisualIntervalFlowDimension {
    kind: "continuous" | "temporal";
    label?: string;
}

export interface VisualIntervalFlowItem {
    label: string;
    start: VisualDataValue;
    end: VisualDataValue;
    detail?: string;
    group?: string;
    endLabel?: string;
    tone: VisualTone;
}

export interface VisualIntervalFlowNode {
    type: "interval-flow";
    label?: string;
    dimension: VisualIntervalFlowDimension;
    items: VisualIntervalFlowItem[];
    edges: VisualFlowEdge[];
}

export interface VisualFlowNode {
    type: "flow";
    label?: string;
    nodes: VisualFlowNodeItem[];
    edges: VisualFlowEdge[];
}

export interface VisualSankeyNodeItem {
    label: string;
    detail?: string;
    tone: VisualTone;
}

export interface VisualSankeyEdge {
    from: string;
    to: string;
    value: number;
    label?: string;
    tone: VisualTone;
}

export interface VisualSankeyNode {
    type: "sankey";
    label?: string;
    nodes: VisualSankeyNodeItem[];
    edges: VisualSankeyEdge[];
}

export interface VisualSunburstNode {
    type: "sunburst";
    label?: string;
    root: VisualHierarchyItem;
}

export interface VisualChordNodeItem {
    label: string;
    tone: VisualTone;
}

export interface VisualChordEdge {
    from: string;
    to: string;
    value: number;
    label?: string;
    tone: VisualTone;
}

export interface VisualChordNode {
    type: "chord";
    label?: string;
    nodes: VisualChordNodeItem[];
    edges: VisualChordEdge[];
}

export interface VisualNetworkNodeItem {
    label: string;
    detail?: string;
    tone: VisualTone;
}

export interface VisualNetworkEdge {
    from: string;
    to: string;
    value?: number;
    label?: string;
    tone: VisualTone;
}

export interface VisualNetworkNode {
    type: "network";
    label?: string;
    nodes: VisualNetworkNodeItem[];
    edges: VisualNetworkEdge[];
}

export interface VisualParallelDimension {
    key: string;
    label: string;
    format?: VisualFormat;
}

export interface VisualParallelRow {
    label: string;
    detail?: string;
    tone: VisualTone;
    values: Record<string, number>;
}

export interface VisualParallelNode {
    type: "parallel";
    label?: string;
    dimensions: VisualParallelDimension[];
    rows: VisualParallelRow[];
}

export interface VisualHierarchyItem {
    label: string;
    detail?: string;
    value?: number;
    tone: VisualTone;
    children?: VisualHierarchyItem[];
}

export interface VisualHierarchyNode {
    type: "hierarchy";
    label?: string;
    root: VisualHierarchyItem;
}

export interface VisualTableColumn {
    key: string;
    label: string;
    type: "text" | "number" | "status" | "bar" | "sparkline" | "heatmap" | "delta" | "rank";
    format?: VisualFormat;
    group?: string;
    appearance?: VisualAppearanceStyle;
}

export interface VisualTableCell {
    value: VisualDataValue | number[] | null;
    detail?: string;
    tone?: VisualTone;
    appearance?: VisualAppearanceStyle;
}

export type VisualTableCells = Record<string, VisualTableCell>;

export interface VisualTableRow {
    cells: VisualTableCells;
    tone: VisualTone;
    emphasis: VisualEmphasis;
    type: "data" | "subtotal" | "total" | "section";
    label?: string;
    group?: string;
    note?: string;
    appearance?: VisualAppearanceStyle;
}

export interface VisualTableNode {
    type: "table";
    label?: string;
    note?: string;
    columns: VisualTableColumn[];
    rows: VisualTableRow[];
}

export type VisualContentNode = Exclude<VisualNode, VisualGroupNode>;

export function isVisualLayoutNode(node: VisualNode): node is VisualGroupNode {
    return node.type === "group";
}
