import { VISUAL_SAFETY_LIMITS } from "./limits";
import type {
    VisualCalloutNode,
    VisualAppearance,
    VisualAppearanceStyle,
    VisualDataValue,
    VisualDatum,
    VisualDirective,
    VisualEmphasis,
    VisualEncodingChannel,
    VisualEvidenceItem,
    VisualEvidenceNode,
    VisualFallbackNode,
    VisualFlowEdge,
    VisualFlowNode,
    VisualFlowNodeItem,
    VisualFormat,
    VisualGroupNode,
    VisualGroupStrategy,
    VisualHeader,
    VisualListItem,
    VisualListNode,
    VisualMarkdownNode,
    VisualMetricNode,
    VisualNode,
    VisualPlotAnnotation,
    VisualPlotDimension,
    VisualPlotFacet,
    VisualPlotLayer,
    VisualPlotLayerFallback,
    VisualPlotMark,
    VisualPlotMeasure,
    VisualPlotNode,
    VisualPlotCurve,
    VisualPlotScale,
    VisualPlotStack,
    VisualQuadrantLabels,
    VisualSankeyEdge,
    VisualSankeyNode,
    VisualSankeyNodeItem,
    VisualSunburstNode,
    VisualChordEdge,
    VisualChordNode,
    VisualChordNodeItem,
    VisualNetworkEdge,
    VisualNetworkNode,
    VisualNetworkNodeItem,
    VisualParallelDimension,
    VisualParallelNode,
    VisualParallelRow,
    VisualHierarchyItem,
    VisualHierarchyNode,
    VisualIntervalFlowDimension,
    VisualIntervalFlowItem,
    VisualIntervalFlowNode,
    VisualTableColumn,
    VisualTableCell,
    VisualTableCells,
    VisualTableNode,
    VisualTableRow,
    VisualTimelineItem,
    VisualTimelineNode,
    VisualTone,
    VisualStepItem,
    VisualStepsNode,
} from "./types";

interface ParseContext {
    nodeCount: number;
}

export function parseVisualDirective(value: unknown): VisualDirective | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["type", "header", "footer", "body"])) {
        return null;
    }
    if (value.type !== "visual") {
        return null;
    }
    const header = parseHeader(value.header);
    const footer = optionalString(value.footer);
    if (header === null || footer === null) {
        return null;
    }
    const body = parseNode(value.body, 1, { nodeCount: 0 });
    if (!body || !containsNonMarkdownNode(body)) {
        return null;
    }
    return {
        type: "visual",
        ...(header ? { header } : {}),
        ...(footer ? { footer } : {}),
        body,
    };
}

function parseHeader(value: unknown): VisualHeader | null | undefined {
    if (value === undefined) {
        return undefined;
    }
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["title", "subtitle"])) {
        return null;
    }
    const title = requiredString(value.title);
    const subtitle = optionalString(value.subtitle);
    if (!title || subtitle === null) {
        return null;
    }
    return { title, ...(subtitle ? { subtitle } : {}) };
}

function parseNode(value: unknown, depth: number, context: ParseContext): VisualNode | null {
    if (
        !isObject(value) ||
        depth > VISUAL_SAFETY_LIMITS.maxDepth ||
        context.nodeCount >= VISUAL_SAFETY_LIMITS.maxNodes
    ) {
        return null;
    }
    context.nodeCount += 1;
    switch (value.type) {
        case "group":
            return parseGroup(value, depth, context);
        case "metric":
            return parseMetric(value);
        case "list":
            return parseList(value);
        case "markdown":
            return parseMarkdown(value);
        case "callout":
            return parseCallout(value);
        case "evidence":
            return parseEvidence(value);
        case "timeline":
            return parseTimeline(value);
        case "steps":
            return parseSteps(value);
        case "plot":
            return parsePlot(value);
        case "flow":
            return parseFlow(value);
        case "interval-flow":
            return parseIntervalFlow(value);
        case "sankey":
            return parseSankey(value);
        case "sunburst":
            return parseSunburst(value);
        case "chord":
            return parseChord(value);
        case "network":
            return parseNetwork(value);
        case "parallel":
            return parseParallel(value);
        case "hierarchy":
            return parseHierarchy(value);
        case "table":
            return parseTable(value);
        default:
            return null;
    }
}

function parseGroup(value: JsonObject, depth: number, context: ParseContext): VisualGroupNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "strategy", "children"])) {
        return null;
    }
    const strategy = parseGroupStrategy(value.strategy);
    const children = parseChildren(value.children, depth, context);
    return children ? { type: "group", strategy, children } : null;
}

function parseChildren(value: unknown, depth: number, context: ParseContext): VisualNode[] | null {
    if (!Array.isArray(value) || value.length === 0 || value.length > VISUAL_SAFETY_LIMITS.maxChildren) {
        return null;
    }
    const children: VisualNode[] = [];
    for (const childValue of value) {
        const child = parseNode(childValue, depth + 1, context);
        // Preserve the original slot so one malformed child does not hide its valid siblings.
        children.push(child ?? parseFallbackNode(childValue));
    }
    return children.length > 0 ? children : null;
}

function parseFallbackNode(value: unknown): VisualFallbackNode {
    if (!isObject(value)) {
        return { type: "fallback" };
    }
    const label = optionalString(value.label);
    const title = label || optionalString(value.title);
    return { type: "fallback", ...(title ? { title } : {}) };
}

function parseMetric(value: JsonObject): VisualMetricNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "value", "unit", "detail", "tone", "emphasis"])) {
        return null;
    }
    const label = requiredString(value.label);
    const metricValue = displayString(value.value);
    const unit = optionalString(value.unit);
    const detail = optionalString(value.detail);
    if (!label || !metricValue || unit === null || detail === null) {
        return null;
    }
    return {
        type: "metric",
        label,
        value: metricValue,
        ...(unit ? { unit } : {}),
        ...(detail ? { detail } : {}),
        tone: parseTone(value.tone),
        emphasis: parseEmphasis(value.emphasis),
    };
}

function parseList(value: JsonObject): VisualListNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "marker", "items"])) {
        return null;
    }
    const label = optionalString(value.label);
    const marker =
        value.marker === "bullet" || value.marker === "check" || value.marker === "rank" || value.marker === "none"
            ? value.marker
            : "bullet";
    if (
        label === null ||
        !Array.isArray(value.items) ||
        value.items.length === 0 ||
        value.items.length > VISUAL_SAFETY_LIMITS.maxListItems
    ) {
        return null;
    }
    const items: VisualListItem[] = [];
    for (const itemValue of value.items) {
        if (!isObject(itemValue) || !hasSafeExtensionKeys(itemValue, ["label", "detail", "value", "tone"])) {
            return null;
        }
        const itemLabel = requiredString(itemValue.label);
        const detail = optionalString(itemValue.detail);
        const itemDisplayValue = optionalDisplayString(itemValue.value);
        if (!itemLabel || detail === null || itemDisplayValue === null) {
            return null;
        }
        items.push({
            label: itemLabel,
            ...(detail ? { detail } : {}),
            ...(itemDisplayValue ? { value: itemDisplayValue } : {}),
            tone: parseTone(itemValue.tone),
        });
    }
    return { type: "list", ...(label ? { label } : {}), marker, items };
}

function parseMarkdown(value: JsonObject): VisualMarkdownNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "content"])) {
        return null;
    }
    const content = requiredString(value.content);
    if (!content || content.length > VISUAL_SAFETY_LIMITS.maxMarkdownLength) {
        return null;
    }
    return { type: "markdown", content };
}

function parseCallout(value: JsonObject): VisualCalloutNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "detail", "tone"])) {
        return null;
    }
    const label = requiredString(value.label);
    const detail = requiredString(value.detail);
    return label && detail ? { type: "callout", label, detail, tone: parseTone(value.tone) } : null;
}

function parseEvidence(value: JsonObject): VisualEvidenceNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "items"])) {
        return null;
    }
    const label = optionalString(value.label);
    if (
        label === null ||
        !Array.isArray(value.items) ||
        value.items.length === 0 ||
        value.items.length > VISUAL_SAFETY_LIMITS.maxEvidenceItems
    ) {
        return null;
    }
    const items: VisualEvidenceItem[] = [];
    for (const itemValue of value.items) {
        if (!isObject(itemValue) || !hasSafeExtensionKeys(itemValue, ["basis", "fact", "interpretation", "strength"])) {
            return null;
        }
        const basis = requiredString(itemValue.basis);
        const fact = requiredString(itemValue.fact);
        const interpretation = optionalString(itemValue.interpretation);
        const strength = parseEvidenceStrength(itemValue.strength);
        if (!basis || !fact || interpretation === null || !strength) {
            return null;
        }
        items.push({ basis, fact, ...(interpretation ? { interpretation } : {}), strength });
    }
    return { type: "evidence", ...(label ? { label } : {}), items };
}

function parseTimeline(value: JsonObject): VisualTimelineNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "items"])) {
        return null;
    }
    const label = optionalString(value.label);
    const itemValues = value.items;
    if (
        label === null ||
        !Array.isArray(itemValues) ||
        itemValues.length === 0 ||
        itemValues.length > VISUAL_SAFETY_LIMITS.maxTimelineItems
    ) {
        return null;
    }
    const items: VisualTimelineItem[] = [];
    for (const itemValue of itemValues) {
        if (!isObject(itemValue) || !hasSafeExtensionKeys(itemValue, ["time", "title", "detail", "tag"])) {
            return null;
        }
        const time = requiredString(itemValue.time);
        const title = requiredString(itemValue.title);
        const detail = optionalString(itemValue.detail);
        const tag = optionalString(itemValue.tag);
        if (!time || !title || detail === null || tag === null) {
            return null;
        }
        items.push({ time, title, ...(detail ? { detail } : {}), ...(tag ? { tag } : {}) });
    }
    return { type: "timeline", ...(label ? { label } : {}), items };
}

function parseSteps(value: JsonObject): VisualStepsNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "current", "items"])) {
        return null;
    }
    const label = optionalString(value.label);
    if (
        label === null ||
        !Array.isArray(value.items) ||
        value.items.length === 0 ||
        value.items.length > VISUAL_SAFETY_LIMITS.maxStepItems
    ) {
        return null;
    }
    const items: VisualStepItem[] = [];
    for (const itemValue of value.items) {
        if (!isObject(itemValue) || !hasSafeExtensionKeys(itemValue, ["title", "detail", "status"])) {
            return null;
        }
        const title = requiredString(itemValue.title);
        const detail = optionalString(itemValue.detail);
        const status = parseStepStatus(itemValue.status);
        if (!title || detail === null || status === null) {
            return null;
        }
        items.push({ title, ...(detail ? { detail } : {}), ...(status ? { status } : {}) });
    }
    const current = parseCurrentStep(value.current, items.length);
    if (current === null) {
        return null;
    }
    return { type: "steps", ...(label ? { label } : {}), ...(current === undefined ? {} : { current }), items };
}

function parseFlow(value: JsonObject): VisualFlowNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "nodes", "edges"])) {
        return null;
    }
    const label = optionalString(value.label);
    const edgeValues = parseEdgeCollection(value);
    if (
        label === null ||
        !Array.isArray(value.nodes) ||
        value.nodes.length === 0 ||
        value.nodes.length > VISUAL_SAFETY_LIMITS.maxFlowNodes ||
        !edgeValues ||
        edgeValues.length > VISUAL_SAFETY_LIMITS.maxFlowEdges
    ) {
        return null;
    }
    const nodes: VisualFlowNodeItem[] = [];
    const nodeLabels = new Set<string>();
    for (const nodeValue of value.nodes) {
        if (!isObject(nodeValue) || !hasSafeExtensionKeys(nodeValue, ["label", "detail", "tone"])) {
            return null;
        }
        const nodeLabel = requiredString(nodeValue.label);
        const detail = optionalString(nodeValue.detail);
        if (!nodeLabel || detail === null || nodeLabels.has(nodeLabel)) {
            return null;
        }
        nodeLabels.add(nodeLabel);
        nodes.push({
            label: nodeLabel,
            ...(detail ? { detail } : {}),
            tone: parseTone(nodeValue.tone),
        });
    }
    const edges: VisualFlowEdge[] = [];
    for (const edgeValue of edgeValues) {
        if (
            !isObject(edgeValue) ||
            !hasSafeExtensionKeys(edgeValue, ["from", "to", "label", "value", "tone", "relation"])
        ) {
            return null;
        }
        const endpoints = parseEdgeEndpoints(edgeValue);
        const edgeLabel = optionalString(edgeValue.label);
        const edgeValueNumber = edgeValue.value === undefined ? undefined : finiteNumber(edgeValue.value);
        const relation = optionalString(edgeValue.relation);
        if (
            !endpoints ||
            edgeLabel === null ||
            (edgeValue.value !== undefined && edgeValueNumber === null) ||
            relation === null ||
            !nodeLabels.has(endpoints.from) ||
            !nodeLabels.has(endpoints.to)
        ) {
            return null;
        }
        const numericValue = edgeValueNumber === null ? undefined : edgeValueNumber;
        edges.push({
            ...endpoints,
            ...(edgeLabel ? { label: edgeLabel } : {}),
            ...(numericValue === undefined ? {} : { value: numericValue }),
            tone: parseTone(edgeValue.tone),
            ...(relation ? { relation } : {}),
        });
    }
    return { type: "flow", ...(label ? { label } : {}), nodes, edges };
}

function parseIntervalFlow(value: JsonObject): VisualIntervalFlowNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "dimension", "items", "edges"])) {
        return null;
    }
    const label = optionalString(value.label);
    const dimension = parseIntervalFlowDimension(value.dimension);
    if (
        label === null ||
        !dimension ||
        !Array.isArray(value.items) ||
        value.items.length === 0 ||
        value.items.length > VISUAL_SAFETY_LIMITS.maxFlowNodes
    ) {
        return null;
    }
    const items: VisualIntervalFlowItem[] = [];
    const itemLabels = new Set<string>();
    for (const itemValue of value.items) {
        const item = parseIntervalFlowItem(itemValue, dimension);
        if (!item || itemLabels.has(item.label)) {
            return null;
        }
        itemLabels.add(item.label);
        items.push(item);
    }
    const edgeValues = parseEdgeCollection(value);
    if (!edgeValues || edgeValues.length > VISUAL_SAFETY_LIMITS.maxFlowEdges) {
        return null;
    }
    const edges = parseIntervalFlowEdges(edgeValues, itemLabels);
    return edges ? { type: "interval-flow", ...(label ? { label } : {}), dimension, items, edges } : null;
}

function parseIntervalFlowDimension(value: unknown): VisualIntervalFlowDimension | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["kind", "label"])) {
        return null;
    }
    const kind = value.kind === "continuous" || value.kind === "temporal" ? value.kind : null;
    const label = optionalString(value.label);
    return kind && label !== null ? { kind, ...(label ? { label } : {}) } : null;
}

function parseIntervalFlowItem(value: unknown, dimension: VisualIntervalFlowDimension): VisualIntervalFlowItem | null {
    if (
        !isObject(value) ||
        !hasSafeExtensionKeys(value, ["label", "start", "end", "detail", "group", "endLabel", "tone"])
    ) {
        return null;
    }
    const label = requiredString(value.label);
    const detail = optionalString(value.detail);
    const group = optionalString(value.group);
    const endLabel = optionalString(value.endLabel);
    const start = parseDimensionValue(value.start, dimension.kind);
    const end = parseDimensionValue(value.end, dimension.kind);
    if (
        !label ||
        start === null ||
        end === null ||
        detail === null ||
        group === null ||
        endLabel === null ||
        compareDimensionValues(start, end, dimension.kind) > 0
    ) {
        return null;
    }
    return {
        label,
        start,
        end,
        ...(detail ? { detail } : {}),
        ...(group ? { group } : {}),
        ...(endLabel ? { endLabel } : {}),
        tone: parseTone(value.tone),
    };
}

function parseIntervalFlowEdges(values: unknown[], itemLabels: Set<string>): VisualFlowEdge[] | null {
    const edges: VisualFlowEdge[] = [];
    for (const value of values) {
        if (!isObject(value) || !hasSafeExtensionKeys(value, ["from", "to", "label", "value", "tone", "relation"])) {
            return null;
        }
        const endpoints = parseEdgeEndpoints(value);
        const label = optionalString(value.label);
        const relation = optionalString(value.relation);
        const amount = value.value === undefined ? undefined : finiteNumber(value.value);
        if (
            !endpoints ||
            label === null ||
            relation === null ||
            (value.value !== undefined && amount === null) ||
            !itemLabels.has(endpoints.from) ||
            !itemLabels.has(endpoints.to)
        ) {
            return null;
        }
        edges.push({
            ...endpoints,
            ...(label ? { label } : {}),
            ...(amount === undefined || amount === null ? {} : { value: amount }),
            ...(relation ? { relation } : {}),
            tone: parseTone(value.tone),
        });
    }
    return edges;
}

function parseSankey(value: JsonObject): VisualSankeyNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "nodes", "edges"])) {
        return null;
    }
    const label = optionalString(value.label);
    const edgeValues = parseEdgeCollection(value);
    if (
        label === null ||
        !Array.isArray(value.nodes) ||
        value.nodes.length === 0 ||
        value.nodes.length > VISUAL_SAFETY_LIMITS.maxSankeyNodes ||
        !edgeValues ||
        edgeValues.length === 0 ||
        edgeValues.length > VISUAL_SAFETY_LIMITS.maxSankeyLinks
    ) {
        return null;
    }
    const nodes: VisualSankeyNodeItem[] = [];
    const nodeLabels = new Set<string>();
    for (const nodeValue of value.nodes) {
        if (!isObject(nodeValue) || !hasSafeExtensionKeys(nodeValue, ["label", "detail", "tone"])) {
            return null;
        }
        const nodeLabel = requiredString(nodeValue.label);
        const detail = optionalString(nodeValue.detail);
        if (!nodeLabel || detail === null || nodeLabels.has(nodeLabel)) {
            return null;
        }
        nodeLabels.add(nodeLabel);
        nodes.push({ label: nodeLabel, ...(detail ? { detail } : {}), tone: parseTone(nodeValue.tone) });
    }
    const edges: VisualSankeyEdge[] = [];
    for (const edgeValue of edgeValues) {
        if (!isObject(edgeValue) || !hasSafeExtensionKeys(edgeValue, ["from", "to", "value", "label", "tone"])) {
            return null;
        }
        const endpoints = parseEdgeEndpoints(edgeValue);
        const numericValue = finiteNumber(edgeValue.value);
        const edgeLabel = optionalString(edgeValue.label);
        if (
            !endpoints ||
            endpoints.from === endpoints.to ||
            numericValue === null ||
            numericValue <= 0 ||
            edgeLabel === null ||
            !nodeLabels.has(endpoints.from) ||
            !nodeLabels.has(endpoints.to)
        ) {
            return null;
        }
        edges.push({
            ...endpoints,
            value: numericValue,
            ...(edgeLabel ? { label: edgeLabel } : {}),
            tone: parseTone(edgeValue.tone),
        });
    }
    return { type: "sankey", ...(label ? { label } : {}), nodes, edges };
}

function parseSunburst(value: JsonObject): VisualSunburstNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "root"])) {
        return null;
    }
    const label = optionalString(value.label);
    const root = parseHierarchyItem(value.root, 1);
    if (label === null || !root || !root.children || root.children.length === 0) {
        return null;
    }
    return { type: "sunburst", ...(label ? { label } : {}), root };
}

function parseChord(value: JsonObject): VisualChordNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "nodes", "edges"])) {
        return null;
    }
    const label = optionalString(value.label);
    const edgeValues = parseEdgeCollection(value);
    if (
        label === null ||
        !Array.isArray(value.nodes) ||
        value.nodes.length < 2 ||
        value.nodes.length > VISUAL_SAFETY_LIMITS.maxChordNodes ||
        !edgeValues ||
        edgeValues.length === 0 ||
        edgeValues.length > VISUAL_SAFETY_LIMITS.maxChordLinks
    ) {
        return null;
    }
    const nodes: VisualChordNodeItem[] = [];
    const nodeLabels = new Set<string>();
    for (const nodeValue of value.nodes) {
        if (!isObject(nodeValue) || !hasSafeExtensionKeys(nodeValue, ["label", "tone"])) {
            return null;
        }
        const nodeLabel = requiredString(nodeValue.label);
        if (!nodeLabel || nodeLabels.has(nodeLabel)) {
            return null;
        }
        nodeLabels.add(nodeLabel);
        nodes.push({ label: nodeLabel, tone: parseTone(nodeValue.tone) });
    }
    const edges: VisualChordEdge[] = [];
    for (const edgeValue of edgeValues) {
        if (!isObject(edgeValue) || !hasSafeExtensionKeys(edgeValue, ["from", "to", "value", "label", "tone"])) {
            return null;
        }
        const endpoints = parseEdgeEndpoints(edgeValue);
        const numericValue = finiteNumber(edgeValue.value);
        const edgeLabel = optionalString(edgeValue.label);
        if (
            !endpoints ||
            numericValue === null ||
            numericValue <= 0 ||
            edgeLabel === null ||
            !nodeLabels.has(endpoints.from) ||
            !nodeLabels.has(endpoints.to)
        ) {
            return null;
        }
        edges.push({
            ...endpoints,
            value: numericValue,
            ...(edgeLabel ? { label: edgeLabel } : {}),
            tone: parseTone(edgeValue.tone),
        });
    }
    return { type: "chord", ...(label ? { label } : {}), nodes, edges };
}

function parseNetwork(value: JsonObject): VisualNetworkNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "nodes", "edges"])) {
        return null;
    }
    const label = optionalString(value.label);
    const edgeValues = parseEdgeCollection(value);
    if (
        label === null ||
        !Array.isArray(value.nodes) ||
        value.nodes.length === 0 ||
        value.nodes.length > VISUAL_SAFETY_LIMITS.maxNetworkNodes ||
        !edgeValues ||
        edgeValues.length > VISUAL_SAFETY_LIMITS.maxNetworkEdges
    ) {
        return null;
    }
    const nodes: VisualNetworkNodeItem[] = [];
    const nodeLabels = new Set<string>();
    for (const nodeValue of value.nodes) {
        if (!isObject(nodeValue) || !hasSafeExtensionKeys(nodeValue, ["label", "detail", "tone"])) {
            return null;
        }
        const nodeLabel = requiredString(nodeValue.label);
        const detail = optionalString(nodeValue.detail);
        if (!nodeLabel || detail === null || nodeLabels.has(nodeLabel)) {
            return null;
        }
        nodeLabels.add(nodeLabel);
        nodes.push({ label: nodeLabel, ...(detail ? { detail } : {}), tone: parseTone(nodeValue.tone) });
    }
    const edges: VisualNetworkEdge[] = [];
    for (const edgeValue of edgeValues) {
        if (!isObject(edgeValue) || !hasSafeExtensionKeys(edgeValue, ["from", "to", "value", "label", "tone"])) {
            return null;
        }
        const endpoints = parseEdgeEndpoints(edgeValue);
        const numericValue = edgeValue.value === undefined ? undefined : finiteNumber(edgeValue.value);
        const edgeLabel = optionalString(edgeValue.label);
        if (
            !endpoints ||
            endpoints.from === endpoints.to ||
            edgeLabel === null ||
            (edgeValue.value !== undefined && numericValue === null) ||
            (numericValue !== null && numericValue !== undefined && numericValue < 0) ||
            !nodeLabels.has(endpoints.from) ||
            !nodeLabels.has(endpoints.to)
        ) {
            return null;
        }
        const value = numericValue === null ? undefined : numericValue;
        edges.push({
            ...endpoints,
            ...(value === undefined ? {} : { value }),
            ...(edgeLabel ? { label: edgeLabel } : {}),
            tone: parseTone(edgeValue.tone),
        });
    }
    return { type: "network", ...(label ? { label } : {}), nodes, edges };
}

function parseParallel(value: JsonObject): VisualParallelNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "dimensions", "rows"])) {
        return null;
    }
    const label = optionalString(value.label);
    if (
        label === null ||
        !Array.isArray(value.dimensions) ||
        value.dimensions.length < 2 ||
        value.dimensions.length > VISUAL_SAFETY_LIMITS.maxParallelDimensions ||
        !Array.isArray(value.rows) ||
        value.rows.length === 0 ||
        value.rows.length > VISUAL_SAFETY_LIMITS.maxParallelRows
    ) {
        return null;
    }
    const dimensions: VisualParallelDimension[] = [];
    const dimensionKeys = new Set<string>();
    for (const dimensionValue of value.dimensions) {
        if (!isObject(dimensionValue) || !hasSafeExtensionKeys(dimensionValue, ["key", "label", "format"])) {
            return null;
        }
        const key = requiredString(dimensionValue.key);
        const dimensionLabel = requiredString(dimensionValue.label);
        const format = parseFormat(dimensionValue.format);
        if (!key || !dimensionLabel || format === null || dimensionKeys.has(key)) {
            return null;
        }
        dimensionKeys.add(key);
        dimensions.push({
            key,
            label: dimensionLabel,
            ...(format ? { format } : {}),
        });
    }
    const rows: VisualParallelRow[] = [];
    const rowLabels = new Set<string>();
    for (const rowValue of value.rows) {
        if (!isObject(rowValue) || !hasSafeExtensionKeys(rowValue, ["label", "detail", "tone", "values"])) {
            return null;
        }
        const rowLabel = requiredString(rowValue.label);
        const detail = optionalString(rowValue.detail);
        if (!rowLabel || detail === null || rowLabels.has(rowLabel)) {
            return null;
        }
        const values = parseParallelValues(rowValue.values, dimensions, dimensionKeys);
        if (!values) {
            return null;
        }
        rowLabels.add(rowLabel);
        rows.push({ label: rowLabel, ...(detail ? { detail } : {}), tone: parseTone(rowValue.tone), values });
    }
    return { type: "parallel", ...(label ? { label } : {}), dimensions, rows };
}

function parseParallelValues(
    value: unknown,
    dimensions: VisualParallelDimension[],
    dimensionKeys: Set<string>,
): Record<string, number> | null {
    if (Array.isArray(value)) {
        if (value.length !== dimensions.length) {
            return null;
        }
        const values: Record<string, number> = {};
        dimensions.forEach((dimension, index) => {
            const parsedValue = finiteNumber(value[index]);
            if (parsedValue !== null) {
                values[dimension.key] = parsedValue;
            }
        });
        return Object.keys(values).length === dimensions.length ? values : null;
    }
    if (!isObject(value)) {
        return null;
    }
    const values: Record<string, number> = {};
    for (const [key, numericValue] of Object.entries(value)) {
        if (!dimensionKeys.has(key)) {
            continue;
        }
        const parsedValue = finiteNumber(numericValue);
        if (parsedValue === null) {
            return null;
        }
        values[key] = parsedValue;
    }
    return Object.keys(values).length === dimensions.length ? values : null;
}

function parseHierarchy(value: JsonObject): VisualHierarchyNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "root"])) {
        return null;
    }
    const label = optionalString(value.label);
    const root = parseHierarchyItem(value.root, 1);
    return label !== null && root ? { type: "hierarchy", ...(label ? { label } : {}), root } : null;
}

function parseHierarchyItem(value: unknown, depth: number): VisualHierarchyItem | null {
    if (
        !isObject(value) ||
        depth > VISUAL_SAFETY_LIMITS.maxHierarchyDepth ||
        !hasSafeExtensionKeys(value, ["label", "detail", "value", "tone", "children"])
    ) {
        return null;
    }
    const label = requiredString(value.label);
    const detail = optionalString(value.detail);
    const itemValue = value.value === undefined ? undefined : finiteNumber(value.value);
    if (!label || detail === null || (value.value !== undefined && itemValue === null)) {
        return null;
    }
    const numericValue = itemValue === null ? undefined : itemValue;
    if (value.children === undefined) {
        return {
            label,
            ...(detail ? { detail } : {}),
            ...(numericValue === undefined ? {} : { value: numericValue }),
            tone: parseTone(value.tone),
        };
    }
    if (
        !Array.isArray(value.children) ||
        value.children.length === 0 ||
        value.children.length > VISUAL_SAFETY_LIMITS.maxHierarchyChildren
    ) {
        return null;
    }
    const children: VisualHierarchyItem[] = [];
    const childLabels = new Set<string>();
    for (const childValue of value.children) {
        const child = parseHierarchyItem(childValue, depth + 1);
        if (!child || childLabels.has(child.label)) {
            return null;
        }
        childLabels.add(child.label);
        children.push(child);
    }
    return {
        label,
        ...(detail ? { detail } : {}),
        ...(numericValue === undefined ? {} : { value: numericValue }),
        tone: parseTone(value.tone),
        children,
    };
}

function parsePlot(value: JsonObject): VisualPlotNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "data", "dimension", "layers", "facet", "annotations"])) {
        return null;
    }
    const label = optionalString(value.label);
    const data = parseData(value.data, VISUAL_SAFETY_LIMITS.maxPlotDataPoints);
    const dimension = parsePlotDimension(value.dimension);
    const facet = value.facet === undefined ? undefined : parsePlotFacet(value.facet);
    if (
        label === null ||
        !data ||
        !dimension ||
        data.some((datum) => datum[dimension.field] === undefined) ||
        (facet && data.some((datum) => datum[facet.field] === undefined)) ||
        (dimension.kind === "continuous" && data.some((datum) => typeof datum[dimension.field] !== "number")) ||
        (dimension.kind === "temporal" &&
            data.some((datum) => parseDimensionValue(datum[dimension.field], "temporal") === null))
    ) {
        return null;
    }
    const layers = parsePlotLayers(value.layers, data, dimension);
    if (!layers) {
        return null;
    }
    const annotations = parsePlotAnnotations(value.annotations, dimension);
    return {
        type: "plot",
        ...(label ? { label } : {}),
        data,
        dimension,
        layers,
        annotations,
        ...(facet ? { facet } : {}),
    };
}

function parsePlotFacet(value: unknown): VisualPlotFacet | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["field", "label", "scales"])) {
        return null;
    }
    const field = requiredString(value.field);
    const label = optionalString(value.label);
    const scales = value.scales === "independent" ? "independent" : "shared";
    return field && label !== null ? { field, ...(label ? { label } : {}), scales } : null;
}

function parsePlotLayers(
    value: unknown,
    data: VisualDatum[],
    dimension: VisualPlotDimension,
): Array<VisualPlotLayer | VisualPlotLayerFallback> | null {
    if (!Array.isArray(value) || value.length === 0 || value.length > VISUAL_SAFETY_LIMITS.maxPlotLayers) {
        return null;
    }
    const layers: Array<VisualPlotLayer | VisualPlotLayerFallback> = [];
    for (const layerValue of value) {
        const layer = parsePlotLayer(layerValue);
        layers.push(layer && validatePlotLayer(layer, data, dimension) ? layer : plotLayerFallback(layerValue));
    }
    return layers;
}

function parsePlotLayer(value: unknown): VisualPlotLayer | null {
    if (
        !isObject(value) ||
        !hasSafeExtensionKeys(value, [
            "mark",
            "measure",
            "series",
            "label",
            "appearance",
            "size",
            "low",
            "high",
            "q1",
            "q3",
            "target",
            "role",
            "stack",
            "curve",
            "quadrantLabels",
        ])
    ) {
        return null;
    }
    const mark = parsePlotMark(value.mark);
    const measure = parsePlotMeasure(value.measure);
    const series = value.series === undefined ? undefined : parseEncodingChannel(value.series);
    const label = value.label === undefined ? undefined : parseEncodingChannel(value.label);
    const appearance = value.appearance === undefined ? undefined : parseAppearance(value.appearance);
    const size = value.size === undefined ? undefined : parseEncodingChannel(value.size);
    const low = value.low === undefined ? undefined : parseEncodingChannel(value.low);
    const high = value.high === undefined ? undefined : parseEncodingChannel(value.high);
    const q1 = value.q1 === undefined ? undefined : parseEncodingChannel(value.q1);
    const q3 = value.q3 === undefined ? undefined : parseEncodingChannel(value.q3);
    const target = value.target === undefined ? undefined : parseEncodingChannel(value.target);
    const role = value.role === undefined ? undefined : parseEncodingChannel(value.role);
    const stack = parsePlotStack(value.stack);
    const curve = parsePlotCurve(value.curve);
    const quadrantLabels = value.quadrantLabels === undefined ? undefined : parseQuadrantLabels(value.quadrantLabels);
    if (
        !mark ||
        !measure ||
        (value.series !== undefined && !series) ||
        (value.label !== undefined && !label) ||
        (value.size !== undefined && !size) ||
        (value.low !== undefined && !low) ||
        (value.high !== undefined && !high) ||
        (value.q1 !== undefined && !q1) ||
        (value.q3 !== undefined && !q3) ||
        (value.target !== undefined && !target) ||
        (value.role !== undefined && !role) ||
        curve === null
    ) {
        return null;
    }
    return {
        mark,
        measure,
        ...(series ? { series } : {}),
        ...(label ? { label } : {}),
        ...(appearance ? { appearance } : {}),
        ...(size ? { size } : {}),
        ...(low ? { low } : {}),
        ...(high ? { high } : {}),
        ...(q1 ? { q1 } : {}),
        ...(q3 ? { q3 } : {}),
        ...(target ? { target } : {}),
        ...(role ? { role } : {}),
        ...(stack ? { stack } : {}),
        curve,
        ...(quadrantLabels ? { quadrantLabels } : {}),
    };
}

function parseAppearance(value: unknown): VisualAppearance | null {
    const style = parseAppearanceStyle(value);
    if (style) {
        return style;
    }
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["field", "styles"])) {
        return null;
    }
    const field = requiredString(value.field);
    if (!field || !isObject(value.styles) || Object.keys(value.styles).length === 0) {
        return null;
    }
    const styles: Record<string, VisualAppearanceStyle> = {};
    for (const [key, styleValue] of Object.entries(value.styles)) {
        const parsedStyle = parseAppearanceStyle(styleValue);
        if (requiredString(key) && parsedStyle) {
            styles[key] = parsedStyle;
        }
    }
    return Object.keys(styles).length > 0 ? { field, styles } : null;
}

function parseAppearanceStyle(value: unknown): VisualAppearanceStyle | null {
    return value === "solid" ||
        value === "dashed" ||
        value === "dotted" ||
        value === "muted" ||
        value === "hatched" ||
        value === "outline"
        ? value
        : null;
}

function parseEncodingChannel(value: unknown): VisualEncodingChannel | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["field", "format", "label"])) {
        return null;
    }
    const field = requiredString(value.field);
    const format = parseFormat(value.format);
    const label = optionalString(value.label);
    if (!field || format === null || label === null) {
        return null;
    }
    return {
        field,
        ...(format ? { format } : {}),
        ...(label ? { label } : {}),
    };
}

function parsePlotDimension(value: unknown): VisualPlotDimension | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["field", "kind", "format", "label"])) {
        return null;
    }
    const channel = parseEncodingChannelWithout(value, "kind");
    const kind =
        value.kind === "discrete" || value.kind === "continuous" || value.kind === "temporal" ? value.kind : null;
    return channel && kind ? { ...channel, kind } : null;
}

function parsePlotMeasure(value: unknown): VisualPlotMeasure | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["field", "scale", "format", "label"])) {
        return null;
    }
    const channel = parseEncodingChannelWithout(value, "scale");
    const scale = parsePlotScale(value.scale);
    return channel && scale ? { ...channel, scale } : null;
}

function parseEncodingChannelWithout(value: JsonObject, omittedKey: string): VisualEncodingChannel | null {
    const channel: JsonObject = {};
    for (const [key, entryValue] of Object.entries(value)) {
        if (key !== omittedKey) {
            channel[key] = entryValue;
        }
    }
    return parseEncodingChannel(channel);
}

function parsePlotScale(value: unknown): VisualPlotScale | null {
    return value === "log" ? "log" : "linear";
}

function parsePlotStack(value: unknown): VisualPlotStack | undefined {
    return value === "absolute" || value === "percent" ? value : undefined;
}

function parsePlotCurve(value: unknown): VisualPlotCurve | null {
    return value === "step" ? "step" : "linear";
}

function plotLayerFallback(value: unknown): VisualPlotLayerFallback {
    if (!isObject(value)) {
        return { fallback: true };
    }
    const label = optionalString(value.label);
    const measure = isObject(value.measure) ? optionalString(value.measure.label) : undefined;
    return { fallback: true, ...(label || measure ? { label: label || measure || undefined } : {}) };
}

function parseQuadrantLabels(value: unknown): VisualQuadrantLabels | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["topLeft", "topRight", "bottomLeft", "bottomRight"])) {
        return null;
    }
    const topLeft = requiredString(value.topLeft);
    const topRight = requiredString(value.topRight);
    const bottomLeft = requiredString(value.bottomLeft);
    const bottomRight = requiredString(value.bottomRight);
    return topLeft && topRight && bottomLeft && bottomRight ? { topLeft, topRight, bottomLeft, bottomRight } : null;
}

function parsePlotAnnotations(value: unknown, dimension: VisualPlotDimension): VisualPlotAnnotation[] {
    if (value === undefined) {
        return [];
    }
    if (!Array.isArray(value) || value.length > VISUAL_SAFETY_LIMITS.maxPlotAnnotations) {
        return [];
    }
    const annotations: VisualPlotAnnotation[] = [];
    for (const annotationValue of value) {
        const annotation = parsePlotAnnotation(annotationValue, dimension);
        if (annotation) {
            annotations.push(annotation);
        }
    }
    return annotations;
}

function parsePlotAnnotation(value: unknown, dimension: VisualPlotDimension): VisualPlotAnnotation | null {
    if (!isObject(value)) {
        return null;
    }
    const label = optionalString(value.label);
    const tone = parseTone(value.tone);
    if (label === null || !tone) {
        return null;
    }
    const common = { ...(label ? { label } : {}), tone };
    switch (value.type) {
        case "point": {
            if (!hasSafeExtensionKeys(value, ["type", "at", "measure", "series", "label", "tone"])) {
                return null;
            }
            const at = parseDimensionValue(value.at, dimension.kind);
            const measure = optionalString(value.measure);
            const series = value.series === undefined ? undefined : parseDataValue(value.series);
            return at !== null && measure !== null && series !== null
                ? {
                      type: "point",
                      at,
                      ...(measure ? { measure } : {}),
                      ...(series === undefined ? {} : { series }),
                      ...common,
                  }
                : null;
        }
        case "reference": {
            if (!hasSafeExtensionKeys(value, ["type", "value", "measure", "label", "tone"])) {
                return null;
            }
            const referenceValue = finiteNumber(value.value);
            const measure = optionalString(value.measure);
            return referenceValue === null || measure === null
                ? null
                : { type: "reference", value: referenceValue, ...(measure ? { measure } : {}), ...common };
        }
        case "measure-range": {
            if (!hasSafeExtensionKeys(value, ["type", "from", "to", "measure", "label", "tone"])) {
                return null;
            }
            const from = finiteNumber(value.from);
            const to = finiteNumber(value.to);
            const measure = optionalString(value.measure);
            return from !== null && to !== null && from < to && measure !== null
                ? { type: "measure-range", from, to, ...(measure ? { measure } : {}), ...common }
                : null;
        }
        case "event": {
            if (!hasSafeExtensionKeys(value, ["type", "at", "label", "tone"])) {
                return null;
            }
            const at = parseDimensionValue(value.at, dimension.kind);
            return at === null ? null : { type: "event", at, ...common };
        }
        case "interval": {
            if (!hasSafeExtensionKeys(value, ["type", "from", "to", "label", "tone"])) {
                return null;
            }
            const from = parseDimensionValue(value.from, dimension.kind);
            const to = parseDimensionValue(value.to, dimension.kind);
            return from !== null && to !== null && compareDimensionValues(from, to, dimension.kind) < 0
                ? { type: "interval", from, to, ...common }
                : null;
        }
        default:
            return null;
    }
}

function parsePlotMark(value: unknown): VisualPlotMark | null {
    return value === "bar" ||
        value === "line" ||
        value === "area" ||
        value === "band-line" ||
        value === "scatter" ||
        value === "bubble" ||
        value === "pie" ||
        value === "donut" ||
        value === "waterfall" ||
        value === "range-bar" ||
        value === "dumbbell" ||
        value === "lollipop" ||
        value === "bullet" ||
        value === "histogram" ||
        value === "box" ||
        value === "heatmap" ||
        value === "quadrant" ||
        value === "funnel" ||
        value === "radar"
        ? value
        : null;
}

function parseTable(value: JsonObject): VisualTableNode | null {
    if (!hasSafeExtensionKeys(value, ["type", "label", "note", "columns", "rows"])) {
        return null;
    }
    const label = optionalString(value.label);
    const tableNote = optionalString(value.note);
    if (
        label === null ||
        tableNote === null ||
        !Array.isArray(value.columns) ||
        value.columns.length === 0 ||
        value.columns.length > VISUAL_SAFETY_LIMITS.maxTableColumns
    ) {
        return null;
    }
    const columns: VisualTableColumn[] = [];
    for (const columnValue of value.columns) {
        const column = parseTableColumn(columnValue);
        if (!column || columns.some((item) => item.key === column.key)) {
            return null;
        }
        columns.push(column);
    }
    if (
        !Array.isArray(value.rows) ||
        value.rows.length === 0 ||
        value.rows.length > VISUAL_SAFETY_LIMITS.maxTableRows
    ) {
        return null;
    }
    const rows: VisualTableRow[] = [];
    for (const rowValue of value.rows) {
        if (
            !isObject(rowValue) ||
            !hasSafeExtensionKeys(rowValue, [
                "cells",
                "type",
                "tone",
                "emphasis",
                "label",
                "group",
                "note",
                "appearance",
            ])
        ) {
            return null;
        }
        const type = parseTableRowType(rowValue.type);
        const cells = type === "section" ? emptyTableCells(columns) : parseTableCells(rowValue.cells, columns);
        const rowLabel = optionalString(rowValue.label);
        const group = optionalString(rowValue.group);
        const note = optionalString(rowValue.note);
        const appearance = rowValue.appearance === undefined ? undefined : parseAppearanceStyle(rowValue.appearance);
        if (!cells || rowLabel === null || (type === "section" && !rowLabel) || group === null || note === null) {
            return null;
        }
        rows.push({
            cells,
            tone: parseTone(rowValue.tone),
            emphasis: parseEmphasis(rowValue.emphasis),
            type,
            ...(rowLabel ? { label: rowLabel } : {}),
            ...(group ? { group } : {}),
            ...(note ? { note } : {}),
            ...(appearance ? { appearance } : {}),
        });
    }
    return { type: "table", ...(label ? { label } : {}), ...(tableNote ? { note: tableNote } : {}), columns, rows };
}

function parseTableColumn(value: unknown): VisualTableColumn | null {
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["key", "label", "type", "format", "group", "appearance"])) {
        return null;
    }
    const key = requiredString(value.key);
    const label = requiredString(value.label);
    const group = optionalString(value.group);
    const appearance = value.appearance === undefined ? undefined : parseAppearanceStyle(value.appearance);
    const type =
        value.type === "text" ||
        value.type === "number" ||
        value.type === "status" ||
        value.type === "bar" ||
        value.type === "sparkline" ||
        value.type === "heatmap" ||
        value.type === "delta" ||
        value.type === "rank"
            ? value.type
            : null;
    const format = parseFormat(value.format);
    if (!key || !label || !type || format === null || group === null) {
        return null;
    }
    return {
        key,
        label,
        type,
        ...(format ? { format } : {}),
        ...(group ? { group } : {}),
        ...(appearance ? { appearance } : {}),
    };
}

function parseTableRowType(value: unknown): VisualTableRow["type"] {
    return value === "subtotal" || value === "total" || value === "section" ? value : "data";
}

function emptyTableCells(columns: VisualTableColumn[]): VisualTableCells {
    return Object.fromEntries(columns.map((column) => [column.key, { value: null }]));
}

function parseTableCells(value: unknown, columns: VisualTableColumn[]): VisualTableCells | null {
    if (!isObject(value)) {
        return null;
    }
    const cells: VisualTableCells = {};
    const columnMap = new Map(columns.map((column) => [column.key, column]));
    for (const [key, entryValue] of Object.entries(value)) {
        const column = columnMap.get(key);
        if (!column) {
            continue;
        }
        const cell = parseTableCell(entryValue);
        if (!cell || !isTableCellAllowed(column.type, cell)) {
            return null;
        }
        cells[key] = cell;
    }
    for (const column of columns) {
        // Preserve a partially generated row without inventing data for omitted cells.
        cells[column.key] ??= { value: null };
    }
    return cells;
}

function parseTableCell(value: unknown): VisualTableCell | null {
    if (!isObject(value)) {
        return null;
    }
    if (!hasSafeExtensionKeys(value, ["value", "detail", "tone", "appearance"])) {
        return null;
    }
    const cellValue = parseTableCellValue(value.value);
    const detail = optionalString(value.detail);
    const appearance = value.appearance === undefined ? undefined : parseAppearanceStyle(value.appearance);
    if (cellValue === undefined || detail === null) {
        return null;
    }
    return {
        value: cellValue,
        ...(detail ? { detail } : {}),
        ...(value.tone !== undefined ? { tone: parseTone(value.tone) } : {}),
        ...(appearance ? { appearance } : {}),
    };
}

function parseTableCellValue(value: unknown): VisualTableCell["value"] | undefined {
    if (value === null) {
        return null;
    }
    if (typeof value === "string" && value.trim().length === 0) {
        // Empty generated cells carry the same absence semantics as canonical null cells.
        return null;
    }
    if (
        Array.isArray(value) &&
        value.length > 0 &&
        value.length <= VISUAL_SAFETY_LIMITS.maxTableSparklinePoints &&
        value.every((entry) => finiteNumber(entry) !== null)
    ) {
        return value as number[];
    }
    return parseDataValue(value) ?? undefined;
}

function isTableCellAllowed(type: VisualTableColumn["type"], cell: VisualTableCell): boolean {
    if (cell.value === null) {
        return true;
    }
    if (type === "sparkline") {
        return Array.isArray(cell.value);
    }
    return !Array.isArray(cell.value);
}

function parseData(value: unknown, maxRows: number): VisualDatum[] | null {
    if (!Array.isArray(value) || value.length === 0 || value.length > maxRows) {
        return null;
    }
    const data: VisualDatum[] = [];
    for (const datumValue of value) {
        const datum = parseDatum(datumValue);
        if (!datum) {
            return null;
        }
        data.push(datum);
    }
    return data;
}

function parseDatum(value: unknown): VisualDatum | null {
    if (!isObject(value)) {
        return null;
    }
    const entries = Object.entries(value);
    if (entries.length === 0 || entries.length > VISUAL_SAFETY_LIMITS.maxPlotFields) {
        return null;
    }
    const datum: VisualDatum = {};
    for (const [key, entryValue] of entries) {
        if (!requiredString(key)) {
            return null;
        }
        const dataValue = parsePlotDataValue(entryValue);
        if (dataValue === undefined) {
            return null;
        }
        datum[key] = dataValue;
    }
    return datum;
}

function validatePlotLayer(layer: VisualPlotLayer, data: VisualDatum[], dimension: VisualPlotDimension): boolean {
    const requiredChannels = [
        layer.measure,
        layer.series,
        layer.label,
        layer.size,
        layer.low,
        layer.high,
        layer.q1,
        layer.q3,
        layer.target,
        layer.role,
    ].filter((channel): channel is VisualEncodingChannel => Boolean(channel));
    if (typeof layer.appearance === "object") {
        requiredChannels.push({ field: layer.appearance.field });
    }
    if (
        data.some(
            (datum) =>
                datum[dimension.field] === undefined ||
                requiredChannels.some((channel) => datum[channel.field] === undefined),
        )
    ) {
        return false;
    }
    const numericChannels = [layer.measure, layer.size, layer.low, layer.high, layer.q1, layer.q3, layer.target].filter(
        (channel): channel is VisualEncodingChannel => Boolean(channel),
    );
    const allowsMeasureGaps = layer.mark === "line" || layer.mark === "area" || layer.mark === "band-line";
    if (
        data.some((datum) =>
            numericChannels.some((channel) => {
                const channelValue = datum[channel.field];
                return channelValue === null && channel === layer.measure && allowsMeasureGaps
                    ? false
                    : typeof channelValue !== "number";
            }),
        )
    ) {
        return false;
    }
    if (
        supportsDimensionKind(layer.mark, "continuous") &&
        dimension.kind === "continuous" &&
        data.some((datum) => typeof datum[dimension.field] !== "number")
    ) {
        return false;
    }
    if (
        supportsDimensionKind(layer.mark, "temporal") &&
        dimension.kind === "temporal" &&
        data.some((datum) => parseDimensionValue(datum[dimension.field], "temporal") === null)
    ) {
        return false;
    }
    if ((layer.mark === "band-line" || layer.mark === "range-bar") && (!layer.low || !layer.high)) {
        return false;
    }
    if (layer.mark === "box" && (!layer.low || !layer.q1 || !layer.q3 || !layer.high)) {
        return false;
    }
    if (
        (layer.mark === "bubble" && !layer.size) ||
        (layer.mark === "bullet" && !layer.target) ||
        ((layer.mark === "heatmap" || layer.mark === "radar" || layer.mark === "dumbbell") && !layer.series) ||
        (layer.stack !== undefined && (layer.mark !== "bar" || !layer.series))
    ) {
        return false;
    }
    if (
        layer.measure.scale === "log" &&
        data.some((datum) => {
            const value = datum[layer.measure.field];
            return typeof value === "number" && value <= 0;
        })
    ) {
        return false;
    }
    return validatePlotLayerValues(layer, data, dimension);
}

function validatePlotLayerValues(layer: VisualPlotLayer, data: VisualDatum[], dimension: VisualPlotDimension): boolean {
    if (layer.stack) {
        return (
            data.every((datum) => numericValue(datum, layer.measure) >= 0) &&
            layer.series !== undefined &&
            hasCompleteSeriesMatrix(data, dimension.field, layer.series.field)
        );
    }
    if (layer.mark === "quadrant" && dimension.kind !== "continuous") {
        return false;
    }
    if (layer.mark === "pie" || layer.mark === "donut" || layer.mark === "funnel") {
        const values = data.map((datum) => numericValue(datum, layer.measure));
        return values.some((value) => value > 0) && values.every((value) => value >= 0);
    }
    if (layer.mark === "bubble" && layer.size && data.some((datum) => numericValue(datum, layer.size!) < 0)) {
        return false;
    }
    if (
        (layer.mark === "range-bar" || layer.mark === "band-line") &&
        layer.low &&
        layer.high &&
        data.some((datum) => !isOrderedRange(datum, layer.low!, layer.measure, layer.high!))
    ) {
        return false;
    }
    if (
        layer.mark === "box" &&
        layer.low &&
        layer.q1 &&
        layer.q3 &&
        layer.high &&
        data.some((datum) => !isOrderedValues(datum, [layer.low!, layer.q1!, layer.measure, layer.q3!, layer.high!]))
    ) {
        return false;
    }
    if (
        layer.mark === "dumbbell" &&
        layer.series &&
        !hasExactSeriesCardinality(data, dimension.field, layer.series.field, 2)
    ) {
        return false;
    }
    if (layer.mark === "radar" && layer.series && !hasCompleteSeriesMatrix(data, dimension.field, layer.series.field)) {
        return false;
    }
    if (layer.mark === "waterfall" && layer.role && !hasValidWaterfallRoles(data, layer.role.field)) {
        return false;
    }
    return true;
}

function numericValue(datum: VisualDatum, channel: VisualEncodingChannel): number {
    const value = datum[channel.field];
    return typeof value === "number" ? value : Number.NaN;
}

function isOrderedRange(
    datum: VisualDatum,
    low: VisualEncodingChannel,
    value: VisualEncodingChannel,
    high: VisualEncodingChannel,
): boolean {
    return isOrderedValues(datum, [low, value, high]);
}

function isOrderedValues(datum: VisualDatum, channels: VisualEncodingChannel[]): boolean {
    const values = channels.map((channel) => numericValue(datum, channel));
    return values.every((value, index) => index === 0 || values[index - 1]! <= value);
}

function hasExactSeriesCardinality(
    data: VisualDatum[],
    dimensionField: string,
    seriesField: string,
    expected: number,
): boolean {
    const valuesByDimension = new Map<string, Set<string>>();
    for (const datum of data) {
        const dimensionValue = String(datum[dimensionField]);
        const values = valuesByDimension.get(dimensionValue) ?? new Set<string>();
        values.add(String(datum[seriesField]));
        valuesByDimension.set(dimensionValue, values);
    }
    return (
        [...valuesByDimension.values()].every((values) => values.size === expected) &&
        data.length === valuesByDimension.size * expected
    );
}

function hasCompleteSeriesMatrix(data: VisualDatum[], dimensionField: string, seriesField: string): boolean {
    const dimensions = new Set(data.map((datum) => String(datum[dimensionField])));
    const series = new Set(data.map((datum) => String(datum[seriesField])));
    const pairs = new Set(data.map((datum) => `${String(datum[dimensionField])}\u0000${String(datum[seriesField])}`));
    return pairs.size === dimensions.size * series.size && pairs.size === data.length;
}

function hasValidWaterfallRoles(data: VisualDatum[], roleField: string): boolean {
    const roles = data.map((datum) => datum[roleField]);
    return (
        roles.every((role) => role === "start" || role === "delta" || role === "total") &&
        roles[0] === "start" &&
        roles[roles.length - 1] === "total"
    );
}

function supportsDimensionKind(mark: VisualPlotMark, kind: "continuous" | "temporal"): boolean {
    if (mark === "quadrant") {
        return kind === "continuous";
    }
    return mark === "line" || mark === "area" || mark === "band-line" || mark === "scatter" || mark === "bubble";
}

function parseDimensionValue(
    value: unknown,
    kind: VisualPlotDimension["kind"] | VisualIntervalFlowDimension["kind"],
): VisualDataValue | null {
    if (kind === "continuous") {
        return finiteNumber(value);
    }
    if (kind === "temporal") {
        const text = requiredString(value);
        return text && Number.isFinite(Date.parse(text)) ? text : null;
    }
    return parseDataValue(value);
}

function comparableDimensionValue(
    value: VisualDataValue,
    kind: VisualPlotDimension["kind"] | VisualIntervalFlowDimension["kind"],
): number | string {
    if (kind === "temporal") {
        return Date.parse(String(value));
    }
    return value;
}

function compareDimensionValues(
    left: VisualDataValue,
    right: VisualDataValue,
    kind: VisualPlotDimension["kind"] | VisualIntervalFlowDimension["kind"],
): number {
    const leftValue = comparableDimensionValue(left, kind);
    const rightValue = comparableDimensionValue(right, kind);
    return typeof leftValue === "number" && typeof rightValue === "number"
        ? leftValue - rightValue
        : String(leftValue).localeCompare(String(rightValue));
}

function parsePlotDataValue(value: unknown): VisualDatum[string] | undefined {
    if (value === null) {
        return null;
    }
    return parseDataValue(value) ?? undefined;
}

function parseGroupStrategy(value: unknown): VisualGroupStrategy {
    return value === "auto" || value === "flow" || value === "compare" || value === "focus" || value === "matrix"
        ? value
        : "auto";
}

function containsNonMarkdownNode(node: VisualNode): boolean {
    if (node.type === "markdown") {
        return false;
    }
    if (node.type !== "group") {
        return true;
    }
    return node.children.some((child) => containsNonMarkdownNode(child));
}

function parseTone(value: unknown): VisualTone {
    return value === "primary" || value === "info" || value === "success" || value === "warning" || value === "danger"
        ? value
        : "neutral";
}

function parseEmphasis(value: unknown): VisualEmphasis {
    return value === "strong" ? "strong" : "normal";
}

function parseEvidenceStrength(value: unknown): VisualEvidenceItem["strength"] | null {
    return value === "strong" || value === "moderate" || value === "weak" || value === "open" ? value : null;
}

function parseStepStatus(value: unknown): VisualStepItem["status"] | null {
    if (value === undefined || (value !== "done" && value !== "active" && value !== "pending")) {
        return undefined;
    }
    return value;
}

function parseCurrentStep(value: unknown, itemCount: number): number | null | undefined {
    if (value === undefined) {
        return undefined;
    }
    return typeof value === "number" && Number.isInteger(value) && value >= 0 && value < itemCount ? value : null;
}

function parseFormat(value: unknown): VisualFormat | null | undefined {
    if (value === undefined) {
        return undefined;
    }
    if (!isObject(value) || !hasSafeExtensionKeys(value, ["type", "unit", "precision"])) {
        return null;
    }
    const type = value.type === "percent" || value.type === "compact" ? value.type : "number";
    const unit = optionalString(value.unit);
    const precision = parsePrecision(value.precision);
    if (unit === null) {
        return null;
    }
    return { type, ...(unit ? { unit } : {}), ...(precision === undefined || precision === null ? {} : { precision }) };
}

function parsePrecision(value: unknown): number | null | undefined {
    if (value === undefined) {
        return undefined;
    }
    const precision = finiteNumber(value);
    return precision !== null && Number.isInteger(precision) && precision >= 0 && precision <= 6 ? precision : null;
}

function parseDataValue(value: unknown): VisualDataValue | null {
    if (typeof value === "number") {
        return Number.isFinite(value) ? value : null;
    }
    return requiredString(value);
}

function finiteNumber(value: unknown): number | null {
    return typeof value === "number" && Number.isFinite(value) ? value : null;
}

function requiredString(value: unknown): string | null {
    if (typeof value !== "string") {
        return null;
    }
    const normalized = value.trim();
    return normalized.length > 0 ? normalized : null;
}

function optionalString(value: unknown): string | null | undefined {
    if (value === undefined || value === null) {
        return undefined;
    }
    if (typeof value === "string" && value.trim().length === 0) {
        return undefined;
    }
    return requiredString(value);
}

function displayString(value: unknown): string | null {
    if (typeof value === "number") {
        return Number.isFinite(value) ? String(value) : null;
    }
    return requiredString(value);
}

function optionalDisplayString(value: unknown): string | null | undefined {
    return value === undefined ? undefined : displayString(value);
}

function parseEdgeCollection(value: JsonObject): unknown[] | null {
    return Array.isArray(value.edges) ? value.edges : null;
}

function parseEdgeEndpoints(value: JsonObject): { from: string; to: string } | null {
    const from = requiredString(value.from);
    const to = requiredString(value.to);
    if (!from || !to) {
        return null;
    }
    return { from, to };
}

function hasSafeExtensionKeys(value: JsonObject, _knownKeys: readonly string[]): boolean {
    // Unsupported fields are ignored, but prototype-related keys never enter the normalized model.
    return Object.keys(value).every((key) => key !== "__proto__" && key !== "prototype" && key !== "constructor");
}

function isObject(value: unknown): value is JsonObject {
    return typeof value === "object" && value !== null && !Array.isArray(value);
}

type JsonObject = Record<string, unknown>;
