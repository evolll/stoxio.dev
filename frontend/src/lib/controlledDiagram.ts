import type { DiagramEdge, DiagramNode, DiagramTag } from "@/lib/types";

export interface DiagramTagTheme {
    nodeClass: string;
}

export interface DiagramLayoutNode {
    id: string;
    label: string;
    detail?: string;
    tag: DiagramTag;
    x: number;
    y: number;
    width: number;
    height: number;
}

export interface DiagramLayoutEdge {
    id: string;
    label?: string;
    path: string;
    labelX: number;
    labelY: number;
}

export interface DiagramLayout {
    width: number;
    height: number;
    nodes: DiagramLayoutNode[];
    edges: DiagramLayoutEdge[];
}

const NODE_WIDTH = 214;
const NODE_HEIGHT = 78;
const DETAIL_NODE_HEIGHT = 96;
const COLUMN_GAP = 112;
const ROW_GAP = 24;
const PADDING_X = 28;
const PADDING_Y = 24;
const CORNER_RADIUS = 12;

const FALLBACK_TAG: DiagramTag = "secondary";

const TAG_THEMES: Record<DiagramTag, DiagramTagTheme> = {
    primary: {
        nodeClass: "diagram-node-primary",
    },
    secondary: {
        nodeClass: "diagram-node-secondary",
    },
    info: {
        nodeClass: "diagram-node-info",
    },
    success: {
        nodeClass: "diagram-node-success",
    },
    warning: {
        nodeClass: "diagram-node-warning",
    },
    danger: {
        nodeClass: "diagram-node-danger",
    },
};

export function diagramTagTheme(tag: DiagramTag): DiagramTagTheme {
    return TAG_THEMES[tag];
}

export function buildDiagramLayout(nodes: DiagramNode[], edges: DiagramEdge[]): DiagramLayout {
    const normalizedNodes = normalizeNodes(nodes);

    if (normalizedNodes.length === 0) {
        return { width: 0, height: 0, nodes: [], edges: [] };
    }

    const normalizedEdges = normalizeEdges(edges, normalizedNodes);
    const depths = computeDepths(normalizedNodes, normalizedEdges);
    const nodesByDepth = groupNodesByDepth(normalizedNodes, depths);
    const maxDepth = Math.max(...Array.from(nodesByDepth.keys()));
    const width = PADDING_X * 2 + (maxDepth + 1) * NODE_WIDTH + maxDepth * COLUMN_GAP;
    const largestColumnHeight = Math.max(...Array.from(nodesByDepth.values()).map(columnHeight));
    const height = PADDING_Y * 2 + largestColumnHeight;
    const layoutNodes = positionNodes(nodesByDepth, height);
    const layoutEdges = routeEdges(normalizedEdges, layoutNodes);

    return { width, height, nodes: layoutNodes, edges: layoutEdges };
}

function normalizeNodes(nodes: DiagramNode[]): DiagramNode[] {
    const ids = new Set<string>();
    const normalizedNodes: DiagramNode[] = [];

    for (const node of nodes) {
        if (!isNonBlankString(node.id) || !isNonBlankString(node.label) || ids.has(node.id)) {
            continue;
        }

        ids.add(node.id);
        normalizedNodes.push({
            id: node.id,
            label: node.label,
            detail: isNonBlankString(node.detail) ? node.detail : undefined,
            tag: normalizeTag(node.tag),
        });
    }

    return normalizedNodes;
}

function normalizeEdges(edges: DiagramEdge[], nodes: DiagramNode[]): DiagramEdge[] {
    const nodeIds = new Set(nodes.map((node) => node.id));
    const normalizedEdges: DiagramEdge[] = [];
    const edgeKeys = new Set<string>();

    for (const edge of edges) {
        if (!nodeIds.has(edge.from) || !nodeIds.has(edge.to) || edge.from === edge.to) {
            continue;
        }

        const edgeKey = `${edge.from}->${edge.to}`;

        if (edgeKeys.has(edgeKey)) {
            continue;
        }

        edgeKeys.add(edgeKey);
        normalizedEdges.push({
            from: edge.from,
            to: edge.to,
            label: isNonBlankString(edge.label) ? edge.label : undefined,
        });
    }

    return normalizedEdges;
}

function normalizeTag(tag: DiagramTag | undefined): DiagramTag {
    if (!tag) {
        return FALLBACK_TAG;
    }

    if (Object.prototype.hasOwnProperty.call(TAG_THEMES, tag)) {
        return tag;
    }

    return FALLBACK_TAG;
}

function computeDepths(nodes: DiagramNode[], edges: DiagramEdge[]): Map<string, number> {
    const incomingCounts = new Map<string, number>();
    const outgoing = new Map<string, string[]>();

    for (const node of nodes) {
        incomingCounts.set(node.id, 0);
        outgoing.set(node.id, []);
    }

    for (const edge of edges) {
        incomingCounts.set(edge.to, (incomingCounts.get(edge.to) ?? 0) + 1);
        outgoing.get(edge.from)?.push(edge.to);
    }

    const roots = nodes.filter((node) => incomingCounts.get(node.id) === 0);
    const queue = roots.length > 0 ? roots.map((node) => node.id) : [nodes[0].id];
    const depths = new Map<string, number>();

    for (const root of queue) {
        depths.set(root, 0);
    }

    while (queue.length > 0) {
        const current = queue.shift();

        if (!current) {
            continue;
        }

        const nextDepth = (depths.get(current) ?? 0) + 1;

        for (const child of outgoing.get(current) ?? []) {
            const existingDepth = depths.get(child);

            if (existingDepth != null && existingDepth >= nextDepth) {
                continue;
            }

            depths.set(child, nextDepth);
            queue.push(child);
        }
    }

    for (const node of nodes) {
        if (!depths.has(node.id)) {
            depths.set(node.id, 0);
        }
    }

    return depths;
}

function groupNodesByDepth(nodes: DiagramNode[], depths: Map<string, number>): Map<number, DiagramNode[]> {
    const nodesByDepth = new Map<number, DiagramNode[]>();

    for (const node of nodes) {
        const depth = depths.get(node.id) ?? 0;
        const bucket = nodesByDepth.get(depth) ?? [];
        bucket.push(node);
        nodesByDepth.set(depth, bucket);
    }

    return nodesByDepth;
}

function columnHeight(nodes: DiagramNode[]): number {
    const nodeHeights = nodes.reduce((total, node) => total + nodeHeight(node), 0);
    return nodeHeights + Math.max(0, nodes.length - 1) * ROW_GAP;
}

function positionNodes(nodesByDepth: Map<number, DiagramNode[]>, height: number): DiagramLayoutNode[] {
    const layoutNodes: DiagramLayoutNode[] = [];
    const depths = Array.from(nodesByDepth.keys()).sort((first, second) => first - second);

    for (const depth of depths) {
        const nodes = nodesByDepth.get(depth) ?? [];
        const x = PADDING_X + depth * (NODE_WIDTH + COLUMN_GAP);
        let y = Math.max(PADDING_Y, (height - columnHeight(nodes)) / 2);

        for (const node of nodes) {
            const height = nodeHeight(node);
            layoutNodes.push({
                id: node.id,
                label: node.label,
                detail: node.detail,
                tag: normalizeTag(node.tag),
                x,
                y,
                width: NODE_WIDTH,
                height,
            });
            y += height + ROW_GAP;
        }
    }

    return layoutNodes.sort((first, second) => first.x - second.x || first.y - second.y);
}

function routeEdges(edges: DiagramEdge[], nodes: DiagramLayoutNode[]): DiagramLayoutEdge[] {
    const nodeById = new Map(nodes.map((node) => [node.id, node]));
    const layoutEdges: DiagramLayoutEdge[] = [];

    edges.forEach((edge, index) => {
        const fromNode = nodeById.get(edge.from);
        const toNode = nodeById.get(edge.to);

        if (!fromNode || !toNode) {
            return;
        }

        const start = { x: fromNode.x + fromNode.width, y: fromNode.y + fromNode.height / 2 };
        const end = { x: toNode.x, y: toNode.y + toNode.height / 2 };
        const labelPoint = edgeLabelPoint(start, end);

        layoutEdges.push({
            id: `${edge.from}-${edge.to}-${index}`,
            label: edge.label,
            path: roundedStepPath(start, end),
            labelX: labelPoint.x,
            labelY: labelPoint.y,
        });
    });

    return layoutEdges;
}

function roundedStepPath(start: Point, end: Point): string {
    if (Math.abs(start.y - end.y) < 1) {
        return `M ${formatNumber(start.x)} ${formatNumber(start.y)} L ${formatNumber(end.x)} ${formatNumber(end.y)}`;
    }

    const direction = end.x >= start.x ? 1 : -1;
    const verticalDirection = end.y >= start.y ? 1 : -1;
    const middleX = start.x + (end.x - start.x) / 2;
    const horizontalRadius = Math.min(
        CORNER_RADIUS,
        Math.abs(middleX - start.x) * 0.5,
        Math.abs(end.x - middleX) * 0.5,
    );
    const verticalRadius = Math.min(CORNER_RADIUS, Math.abs(end.y - start.y) * 0.5);
    const radius = Math.max(0, Math.min(horizontalRadius, verticalRadius));

    if (radius < 1) {
        return `M ${formatNumber(start.x)} ${formatNumber(start.y)} L ${formatNumber(middleX)} ${formatNumber(start.y)} L ${formatNumber(middleX)} ${formatNumber(end.y)} L ${formatNumber(end.x)} ${formatNumber(end.y)}`;
    }

    return [
        `M ${formatNumber(start.x)} ${formatNumber(start.y)}`,
        `L ${formatNumber(middleX - direction * radius)} ${formatNumber(start.y)}`,
        `Q ${formatNumber(middleX)} ${formatNumber(start.y)} ${formatNumber(middleX)} ${formatNumber(start.y + verticalDirection * radius)}`,
        `L ${formatNumber(middleX)} ${formatNumber(end.y - verticalDirection * radius)}`,
        `Q ${formatNumber(middleX)} ${formatNumber(end.y)} ${formatNumber(middleX + direction * radius)} ${formatNumber(end.y)}`,
        `L ${formatNumber(end.x)} ${formatNumber(end.y)}`,
    ].join(" ");
}

function edgeLabelPoint(start: Point, end: Point): Point {
    return {
        x: start.x + (end.x - start.x) / 2,
        y: start.y + (end.y - start.y) / 2,
    };
}

function nodeHeight(node: DiagramNode): number {
    return node.detail ? DETAIL_NODE_HEIGHT : NODE_HEIGHT;
}

function isNonBlankString(value: unknown): value is string {
    return typeof value === "string" && value.trim().length > 0;
}

function formatNumber(value: number): string {
    return Number(value.toFixed(2)).toString();
}

interface Point {
    x: number;
    y: number;
}
