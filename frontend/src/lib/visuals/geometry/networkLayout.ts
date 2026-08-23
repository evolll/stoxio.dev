import {
    forceCenter,
    forceCollide,
    forceLink,
    forceManyBody,
    forceSimulation,
    type SimulationLinkDatum,
    type SimulationNodeDatum,
} from "d3-force";
import type { VisualNetworkEdge, VisualNetworkNode, VisualNetworkNodeItem } from "../types";
import { connectedColorFamilies } from "../colorFamilies";
import { truncateLabel } from "./shared";

export interface NetworkLayoutNode extends VisualNetworkNodeItem, SimulationNodeDatum {
    id: string;
    width: number;
    height: number;
    collisionRadius: number;
    family: number;
    variant: number;
    degree: number;
    displayLabel: string;
    displayDetail?: string;
}

export interface NetworkLayoutEdge extends SimulationLinkDatum<NetworkLayoutNode> {
    edge: VisualNetworkEdge;
    index: number;
    family: number;
    variant: number;
    curve: number;
}

export interface NetworkDiagramLayout {
    width: number;
    height: number;
    nodes: NetworkLayoutNode[];
    edges: NetworkLayoutEdge[];
}

export function createNetworkLayout(node: VisualNetworkNode, chartWidth: number): NetworkDiagramLayout {
    const degreeByNode = calculateDegrees(node);
    const colorFamilies = connectedColorFamilies(node.nodes, node.edges);
    const nodes = node.nodes.map((item) =>
        createLayoutNode(item, chartWidth, degreeByNode.get(item.label) ?? 0, {
            family: colorFamilies.familyByNode.get(item.label) ?? 0,
            variant: colorFamilies.variantByNode.get(item.label) ?? 0,
        }),
    );
    const columnCount = calculateColumnCount(nodes, chartWidth);
    const rowCount = Math.max(1, Math.ceil(nodes.length / columnCount));
    const chartHeight = calculateChartHeight(nodes, rowCount);
    seedNodePositions(nodes, chartWidth, chartHeight, columnCount, rowCount);
    const edges = node.edges.map((edge, index) => ({
        edge,
        index,
        source: edge.from,
        target: edge.to,
        family: colorFamilies.familyByEdge[index] ?? 0,
        variant: colorFamilies.variantByEdge[index] ?? 0,
        curve: 0,
    }));
    assignEdgeCurves(edges);

    const simulation = forceSimulation<NetworkLayoutNode>(nodes)
        .force(
            "link",
            forceLink<NetworkLayoutNode, NetworkLayoutEdge>(edges)
                .id((item) => item.id)
                .distance((item) => networkLinkDistance(item))
                .strength(0.76),
        )
        .force("charge", forceManyBody<NetworkLayoutNode>().strength(-300))
        .force("center", forceCenter(chartWidth / 2, chartHeight / 2))
        .force(
            "collide",
            forceCollide<NetworkLayoutNode>()
                .radius((item) => item.collisionRadius)
                .strength(1),
        )
        .stop();

    for (let index = 0; index < 340; index += 1) {
        simulation.tick();
        constrainNodes(nodes, chartWidth, chartHeight);
    }
    resolveNodeOverlaps(nodes, chartWidth, chartHeight);
    simulation.stop();

    return {
        width: chartWidth,
        height: chartHeight,
        nodes,
        edges,
    };
}

export function networkEdgePath(edge: NetworkLayoutEdge): string {
    const source = networkEdgeSource(edge);
    const target = networkEdgeTarget(edge);
    const start = nodeAnchor(source, target.x ?? 0, target.y ?? 0);
    const end = nodeAnchor(target, source.x ?? 0, source.y ?? 0);
    if (edge.curve === 0) {
        return `M${start.x},${start.y} L${end.x},${end.y}`;
    }
    const control = edgeControlPoint(start, end, edge.curve);
    return `M${start.x},${start.y} Q${control.x},${control.y} ${end.x},${end.y}`;
}

export function networkEdgeLabelPosition(edge: NetworkLayoutEdge): { x: number; y: number } {
    const source = networkEdgeSource(edge);
    const target = networkEdgeTarget(edge);
    const start = nodeAnchor(source, target.x ?? 0, target.y ?? 0);
    const end = nodeAnchor(target, source.x ?? 0, source.y ?? 0);
    const control = edgeControlPoint(start, end, edge.curve);
    return {
        x: (start.x + control.x * 2 + end.x) / 4,
        y: (start.y + control.y * 2 + end.y) / 4 - 5,
    };
}

export function visibleNetworkEdgeLabels(layout: NetworkDiagramLayout): NetworkLayoutEdge[] {
    if (layout.edges.length > 12) {
        return [];
    }
    const occupied = layout.nodes.map((node) => ({
        left: (node.x ?? 0) - node.width / 2 - 4,
        right: (node.x ?? 0) + node.width / 2 + 4,
        top: (node.y ?? 0) - node.height / 2 - 4,
        bottom: (node.y ?? 0) + node.height / 2 + 4,
    }));
    const labels: NetworkLayoutEdge[] = [];
    const candidates = [...layout.edges]
        .filter((edge) => Boolean(edge.edge.label))
        .sort((left, right) => (right.edge.value ?? 0) - (left.edge.value ?? 0) || left.index - right.index);

    for (const edge of candidates) {
        const label = edge.edge.label ?? "";
        const position = networkEdgeLabelPosition(edge);
        const width = Math.min(112, Math.max(28, Array.from(label).length * 6.2 + 10));
        const bounds = {
            left: position.x - width / 2,
            right: position.x + width / 2,
            top: position.y - 11,
            bottom: position.y + 4,
        };
        if (occupied.some((item) => rectanglesOverlap(bounds, item))) {
            continue;
        }
        occupied.push(bounds);
        labels.push(edge);
    }
    return labels;
}

export function networkEdgeSource(edge: NetworkLayoutEdge): NetworkLayoutNode {
    return edge.source as NetworkLayoutNode;
}

export function networkEdgeTarget(edge: NetworkLayoutEdge): NetworkLayoutNode {
    return edge.target as NetworkLayoutNode;
}

function calculateDegrees(node: VisualNetworkNode): Map<string, number> {
    const degreeByNode = new Map(node.nodes.map((item) => [item.label, 0]));
    for (const edge of node.edges) {
        degreeByNode.set(edge.from, (degreeByNode.get(edge.from) ?? 0) + 1);
        degreeByNode.set(edge.to, (degreeByNode.get(edge.to) ?? 0) + 1);
    }
    return degreeByNode;
}

function createLayoutNode(
    item: VisualNetworkNodeItem,
    chartWidth: number,
    degree: number,
    color: { family: number; variant: number },
): NetworkLayoutNode {
    const displayLabel = truncateLabel(item.label, chartWidth < 480 ? 16 : 21);
    const displayDetail = item.detail ? truncateLabel(item.detail, chartWidth < 480 ? 18 : 24) : undefined;
    const widestText = Math.max(Array.from(displayLabel).length, Array.from(displayDetail ?? "").length);
    const width = Math.min(chartWidth < 480 ? 156 : 180, Math.max(104, 30 + widestText * 7.2));
    const height = displayDetail ? 50 : 34;
    return {
        ...item,
        id: item.label,
        width,
        height,
        collisionRadius: Math.max(width, height) / 2 + 13,
        family: color.family,
        variant: color.variant,
        degree,
        displayLabel,
        ...(displayDetail ? { displayDetail } : {}),
    };
}

function calculateColumnCount(nodes: readonly NetworkLayoutNode[], chartWidth: number): number {
    const widestNode = Math.max(...nodes.map((item) => item.width), 104);
    return Math.max(1, Math.floor((chartWidth - 40) / (widestNode + 30)));
}

function calculateChartHeight(nodes: readonly NetworkLayoutNode[], rowCount: number): number {
    const widestNode = Math.max(...nodes.map((item) => item.width), 104);
    const tallestNode = Math.max(...nodes.map((item) => item.height), 34);
    const rowGap = Math.max(110, Math.round(widestNode * 0.78), tallestNode + 58);
    return Math.max(380, rowCount * rowGap + 72);
}

function seedNodePositions(
    nodes: NetworkLayoutNode[],
    chartWidth: number,
    chartHeight: number,
    columnCount: number,
    rowCount: number,
): void {
    const horizontalPadding = 24;
    const verticalPadding = 38;
    for (const [index, node] of nodes.entries()) {
        const column = index % columnCount;
        const row = Math.floor(index / columnCount);
        node.x = horizontalPadding + ((column + 0.5) * (chartWidth - horizontalPadding * 2)) / columnCount;
        node.y = verticalPadding + ((row + 0.5) * (chartHeight - verticalPadding * 2)) / rowCount;
    }
}

function assignEdgeCurves(edges: NetworkLayoutEdge[]): void {
    const groups = new Map<string, NetworkLayoutEdge[]>();
    for (const edge of edges) {
        const key =
            edge.edge.from < edge.edge.to
                ? `${edge.edge.from}\u0000${edge.edge.to}`
                : `${edge.edge.to}\u0000${edge.edge.from}`;
        const group = groups.get(key) ?? [];
        group.push(edge);
        groups.set(key, group);
    }
    for (const group of groups.values()) {
        const hasOpposingDirection = group.some((edge) =>
            group.some((candidate) => candidate.edge.from === edge.edge.to && candidate.edge.to === edge.edge.from),
        );
        for (const [index, edge] of group.entries()) {
            const centerOffset = index - (group.length - 1) / 2;
            const directionOffset =
                hasOpposingDirection && edge.edge.from > edge.edge.to ? -8 : hasOpposingDirection ? 8 : 0;
            edge.curve = centerOffset * 14 + directionOffset;
        }
    }
}

function networkLinkDistance(edge: NetworkLayoutEdge): number {
    const source = edge.source as NetworkLayoutNode;
    const target = edge.target as NetworkLayoutNode;
    return Math.max(136, (source.collisionRadius ?? 56) + (target.collisionRadius ?? 56) + 36);
}

function constrainNodes(nodes: readonly NetworkLayoutNode[], chartWidth: number, chartHeight: number): void {
    for (const node of nodes) {
        const horizontalMargin = node.width / 2 + 12;
        const verticalMargin = node.height / 2 + 12;
        node.x = clamp(node.x ?? chartWidth / 2, horizontalMargin, chartWidth - horizontalMargin);
        node.y = clamp(node.y ?? chartHeight / 2, verticalMargin, chartHeight - verticalMargin);
    }
}

function resolveNodeOverlaps(nodes: NetworkLayoutNode[], chartWidth: number, chartHeight: number): void {
    for (let iteration = 0; iteration < 16; iteration += 1) {
        let changed = false;
        for (let leftIndex = 0; leftIndex < nodes.length; leftIndex += 1) {
            for (let rightIndex = leftIndex + 1; rightIndex < nodes.length; rightIndex += 1) {
                const left = nodes[leftIndex]!;
                const right = nodes[rightIndex]!;
                const horizontalOverlap =
                    (left.width + right.width) / 2 + 12 - Math.abs((right.x ?? 0) - (left.x ?? 0));
                const verticalOverlap =
                    (left.height + right.height) / 2 + 12 - Math.abs((right.y ?? 0) - (left.y ?? 0));
                if (horizontalOverlap <= 0 || verticalOverlap <= 0) {
                    continue;
                }
                separateNodes(left, right, horizontalOverlap, verticalOverlap);
                changed = true;
            }
        }
        constrainNodes(nodes, chartWidth, chartHeight);
        if (!changed) {
            return;
        }
    }
}

function separateNodes(
    left: NetworkLayoutNode,
    right: NetworkLayoutNode,
    horizontalOverlap: number,
    verticalOverlap: number,
): void {
    const leftX = left.x ?? 0;
    const rightX = right.x ?? 0;
    const leftY = left.y ?? 0;
    const rightY = right.y ?? 0;
    if (horizontalOverlap < verticalOverlap) {
        const direction = rightX >= leftX ? 1 : -1;
        left.x = leftX - (direction * horizontalOverlap) / 2;
        right.x = rightX + (direction * horizontalOverlap) / 2;
        return;
    }
    const direction = rightY >= leftY ? 1 : -1;
    left.y = leftY - (direction * verticalOverlap) / 2;
    right.y = rightY + (direction * verticalOverlap) / 2;
}

function nodeAnchor(node: NetworkLayoutNode, targetX: number, targetY: number): { x: number; y: number } {
    const originX = node.x ?? 0;
    const originY = node.y ?? 0;
    const deltaX = targetX - originX;
    const deltaY = targetY - originY;
    const horizontalRatio = Math.abs(deltaX) / (node.width / 2 + 5);
    const verticalRatio = Math.abs(deltaY) / (node.height / 2 + 5);
    const ratio = Math.max(horizontalRatio, verticalRatio, 1);
    return {
        x: originX + deltaX / ratio,
        y: originY + deltaY / ratio,
    };
}

function edgeControlPoint(
    start: { x: number; y: number },
    end: { x: number; y: number },
    curve: number,
): { x: number; y: number } {
    const deltaX = end.x - start.x;
    const deltaY = end.y - start.y;
    const length = Math.hypot(deltaX, deltaY) || 1;
    return {
        x: (start.x + end.x) / 2 - (deltaY / length) * curve,
        y: (start.y + end.y) / 2 + (deltaX / length) * curve,
    };
}

function rectanglesOverlap(
    left: { left: number; right: number; top: number; bottom: number },
    right: { left: number; right: number; top: number; bottom: number },
): boolean {
    return left.left < right.right && left.right > right.left && left.top < right.bottom && left.bottom > right.top;
}

function clamp(value: number, minimum: number, maximum: number): number {
    return Math.max(minimum, Math.min(maximum, value));
}
