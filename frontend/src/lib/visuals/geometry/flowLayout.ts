import type { VisualFlowEdge, VisualFlowNode, VisualFlowNodeItem } from "../types";
import { directedColorFamilies } from "../colorFamilies";

export interface FlowLayoutNode {
    item: VisualFlowNodeItem;
    level: number;
    row: number;
    x: number;
    y: number;
    width: number;
    height: number;
    rowTop: number;
    rowBottom: number;
    family: number;
    variant: number;
}

export interface FlowRoute {
    side: "top" | "bottom";
    lane: number;
}

export interface FlowLayoutEdge {
    edge: VisualFlowEdge;
    index: number;
    source: FlowLayoutNode;
    target: FlowLayoutNode;
    sourcePortY: number;
    targetPortY: number;
    route?: FlowRoute;
    family: number;
    variant: number;
}

export interface FlowDiagramLayout {
    width: number;
    height: number;
    nodes: FlowLayoutNode[];
    edges: FlowLayoutEdge[];
}

interface EdgeRouteCandidate {
    edgeIndex: number;
    startLevel: number;
    endLevel: number;
    side: FlowRoute["side"];
}

interface NodeConnections {
    incoming: number[];
    outgoing: number[];
}

interface FlowRow {
    levels: string[][];
    top: number;
    bottom: number;
}

const HORIZONTAL_PADDING = 24;
const HORIZONTAL_GAP = 52;
const VERTICAL_GAP = 18;
const ROW_GAP = 12;

export function createFlowLayout(node: VisualFlowNode, chartWidth: number): FlowDiagramLayout {
    const levels = orderLevels(createLevels(node), node.edges);
    const levelByLabel = new Map(levels.flatMap((labels, level) => labels.map((label) => [label, level] as const)));
    const connections = createConnections(node);
    const nodeWidth = chartWidth < 480 ? 152 : 176;
    const nodeHeightByLabel = createNodeHeights(node, connections);
    const routeAssignments = assignRoutes(node.edges, levelByLabel);
    const routeLaneCount = Math.max(routeAssignments.topLanes, routeAssignments.bottomLanes, 0);
    const routeMargin = 34 + routeLaneCount * 18;
    const levelsPerRow = calculateLevelsPerRow(chartWidth, nodeWidth);
    const rows = createRows(levels, nodeHeightByLabel, levelsPerRow, routeMargin);
    const chartHeight = Math.max(300, rows.at(-1)?.bottom ?? 0);
    const positions = createPositions(rows, nodeHeightByLabel, nodeWidth, chartWidth, levelsPerRow, routeMargin);
    const colorFamilies = directedColorFamilies(node.nodes, node.edges);
    const layoutNodes = node.nodes.map((item) => {
        const position = positions.get(item.label) ?? {
            row: 0,
            x: HORIZONTAL_PADDING,
            y: routeMargin,
            rowTop: 0,
            rowBottom: chartHeight,
        };
        return {
            item,
            level: levelByLabel.get(item.label) ?? 0,
            row: position.row,
            x: position.x,
            y: position.y,
            width: nodeWidth,
            height: nodeHeightByLabel.get(item.label) ?? 52,
            rowTop: position.rowTop,
            rowBottom: position.rowBottom,
            family: colorFamilies.familyByNode.get(item.label) ?? 0,
            variant: colorFamilies.variantByNode.get(item.label) ?? 0,
        };
    });
    const layoutNodeByLabel = new Map(layoutNodes.map((item) => [item.item.label, item]));
    const portAssignments = createPortAssignments(node.edges, layoutNodeByLabel, connections);
    const layoutEdges = node.edges.flatMap((edge, index) => {
        const source = layoutNodeByLabel.get(edge.from);
        const target = layoutNodeByLabel.get(edge.to);
        if (!source || !target) {
            return [];
        }
        const ports = portAssignments.get(index);
        return [
            {
                edge,
                index,
                source,
                target,
                sourcePortY: ports?.sourcePortY ?? source.y + source.height / 2,
                targetPortY: ports?.targetPortY ?? target.y + target.height / 2,
                ...(routeAssignments.routes.get(index) ? { route: routeAssignments.routes.get(index) } : {}),
                family: colorFamilies.familyByEdge[index] ?? source.family,
                variant: colorFamilies.variantByEdge[index] ?? source.variant,
            },
        ];
    });

    return {
        width: chartWidth,
        height: chartHeight,
        nodes: layoutNodes,
        edges: layoutEdges,
    };
}

export function flowEdgePath(edge: FlowLayoutEdge): string {
    if (edge.source.row !== edge.target.row) {
        return crossRowEdgePath(edge);
    }
    const isForward = edge.target.x > edge.source.x || (edge.target.x === edge.source.x && edge.route?.side === "top");
    const startX = isForward ? edge.source.x + edge.source.width + 6 : edge.source.x - 6;
    const endX = isForward ? edge.target.x - 10 : edge.target.x + edge.target.width + 10;
    if (!edge.route) {
        const controlDistance = Math.max(28, Math.abs(endX - startX) * 0.45);
        const direction = isForward ? 1 : -1;
        return `M${startX},${edge.sourcePortY} C${startX + direction * controlDistance},${edge.sourcePortY} ${endX - direction * controlDistance},${edge.targetPortY} ${endX},${edge.targetPortY}`;
    }
    const routeY = flowRouteY(edge, edge.route);
    const direction = isForward ? 1 : -1;
    const startControlX = startX + direction * 26;
    const endControlX = endX - direction * 26;
    return `M${startX},${edge.sourcePortY} C${startControlX},${edge.sourcePortY} ${startControlX},${routeY} ${startControlX},${routeY} L${endControlX},${routeY} C${endControlX},${routeY} ${endControlX},${edge.targetPortY} ${endX},${edge.targetPortY}`;
}

export function flowEdgeLabelPosition(edge: FlowLayoutEdge): { x: number; y: number } {
    if (edge.source.row !== edge.target.row) {
        return {
            x: (edge.source.x + edge.source.width / 2 + edge.target.x + edge.target.width / 2) / 2,
            y: (crossRowStartY(edge) + crossRowEndY(edge)) / 2 - 7,
        };
    }
    if (edge.route) {
        return {
            x: (edge.source.x + edge.source.width + edge.target.x) / 2,
            y: flowRouteY(edge, edge.route) + (edge.route.side === "top" ? -5 : 13),
        };
    }
    return {
        x: (edge.source.x + edge.source.width + edge.target.x) / 2,
        y: (edge.sourcePortY + edge.targetPortY) / 2 - 7,
    };
}

export function visibleFlowEdgeLabels(layout: FlowDiagramLayout): FlowLayoutEdge[] {
    if (layout.edges.length > 10) {
        return [];
    }
    const occupied = layout.nodes.map((node) => ({
        left: node.x - 4,
        right: node.x + node.width + 4,
        top: node.y - 4,
        bottom: node.y + node.height + 4,
    }));
    const labels: FlowLayoutEdge[] = [];

    for (const edge of layout.edges) {
        if (!edge.edge.label) {
            continue;
        }
        const position = flowEdgeLabelPosition(edge);
        const labelWidth = Math.min(118, Math.max(28, Array.from(edge.edge.label).length * 6.4 + 10));
        const bounds = {
            left: position.x - labelWidth / 2,
            right: position.x + labelWidth / 2,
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

function createLevels(node: VisualFlowNode): string[][] {
    const incoming = new Map(node.nodes.map((item) => [item.label, 0]));
    const outgoing = new Map<string, string[]>();
    for (const edge of node.edges) {
        incoming.set(edge.to, (incoming.get(edge.to) ?? 0) + 1);
        const targets = outgoing.get(edge.from) ?? [];
        targets.push(edge.to);
        outgoing.set(edge.from, targets);
    }

    const remaining = new Set(node.nodes.map((item) => item.label));
    const levels: string[][] = [];
    while (remaining.size > 0) {
        const current = node.nodes
            .map((item) => item.label)
            .filter((label) => remaining.has(label) && (incoming.get(label) ?? 0) === 0);
        const selected = current.length > 0 ? current : [node.nodes.find((item) => remaining.has(item.label))!.label];
        levels.push(selected);
        for (const label of selected) {
            remaining.delete(label);
            for (const target of outgoing.get(label) ?? []) {
                incoming.set(target, Math.max(0, (incoming.get(target) ?? 0) - 1));
            }
        }
    }
    return levels;
}

function orderLevels(levels: string[][], edges: readonly VisualFlowEdge[]): string[][] {
    const ordered = levels.map((level) => [...level]);
    const levelByLabel = new Map(ordered.flatMap((labels, level) => labels.map((label) => [label, level] as const)));

    for (let iteration = 0; iteration < 4; iteration += 1) {
        for (let level = 1; level < ordered.length; level += 1) {
            sortLevel(ordered[level]!, ordered, edges, levelByLabel, level, "previous");
        }
        for (let level = ordered.length - 2; level >= 0; level -= 1) {
            sortLevel(ordered[level]!, ordered, edges, levelByLabel, level, "next");
        }
    }
    return ordered;
}

function sortLevel(
    labels: string[],
    levels: readonly string[][],
    edges: readonly VisualFlowEdge[],
    levelByLabel: ReadonlyMap<string, number>,
    currentLevel: number,
    direction: "previous" | "next",
): void {
    const positions = new Map(levels.flatMap((level) => level.map((label, index) => [label, index] as const)));
    labels.sort((left, right) => {
        const leftScore = barycenter(left, edges, positions, levelByLabel, currentLevel, direction);
        const rightScore = barycenter(right, edges, positions, levelByLabel, currentLevel, direction);
        if (leftScore !== rightScore) {
            return leftScore - rightScore;
        }
        return (positions.get(left) ?? 0) - (positions.get(right) ?? 0);
    });
}

function barycenter(
    label: string,
    edges: readonly VisualFlowEdge[],
    positions: ReadonlyMap<string, number>,
    levelByLabel: ReadonlyMap<string, number>,
    currentLevel: number,
    direction: "previous" | "next",
): number {
    const relatedPositions: number[] = [];
    for (const edge of edges) {
        const related = edge.to === label ? edge.from : edge.from === label ? edge.to : undefined;
        if (!related) {
            continue;
        }
        const relatedLevel = levelByLabel.get(related);
        if (
            relatedLevel === undefined ||
            (direction === "previous" && relatedLevel >= currentLevel) ||
            (direction === "next" && relatedLevel <= currentLevel)
        ) {
            continue;
        }
        relatedPositions.push(positions.get(related) ?? 0);
    }
    if (relatedPositions.length === 0) {
        return positions.get(label) ?? 0;
    }
    return relatedPositions.reduce((total, value) => total + value, 0) / relatedPositions.length;
}

function createConnections(node: VisualFlowNode): Map<string, NodeConnections> {
    const connections = new Map<string, NodeConnections>();
    for (const item of node.nodes) {
        connections.set(item.label, { incoming: [], outgoing: [] });
    }
    for (const [index, edge] of node.edges.entries()) {
        connections.get(edge.from)?.outgoing.push(index);
        connections.get(edge.to)?.incoming.push(index);
    }
    return connections;
}

function createNodeHeights(
    node: VisualFlowNode,
    connections: ReadonlyMap<string, NodeConnections>,
): Map<string, number> {
    const heights = new Map<string, number>();
    for (const item of node.nodes) {
        const connection = connections.get(item.label);
        const portCount = Math.max(connection?.incoming.length ?? 0, connection?.outgoing.length ?? 0);
        const contentHeight = item.detail ? 64 : 48;
        heights.set(item.label, Math.max(contentHeight, 28 + (portCount + 1) * 12));
    }
    return heights;
}

function assignRoutes(
    edges: readonly VisualFlowEdge[],
    levelByLabel: ReadonlyMap<string, number>,
): {
    routes: Map<number, FlowRoute>;
    topLanes: number;
    bottomLanes: number;
} {
    const candidates: EdgeRouteCandidate[] = [];
    for (const [index, edge] of edges.entries()) {
        const fromLevel = levelByLabel.get(edge.from) ?? 0;
        const toLevel = levelByLabel.get(edge.to) ?? 0;
        if (toLevel === fromLevel || toLevel < fromLevel || toLevel - fromLevel > 1) {
            candidates.push({
                edgeIndex: index,
                startLevel: Math.min(fromLevel, toLevel),
                endLevel: Math.max(fromLevel, toLevel),
                side: toLevel > fromLevel ? "top" : "bottom",
            });
        }
    }
    const routes = new Map<number, FlowRoute>();
    const topLanes = assignRouteLanes(
        candidates.filter((item) => item.side === "top"),
        routes,
    );
    const bottomLanes = assignRouteLanes(
        candidates.filter((item) => item.side === "bottom"),
        routes,
    );
    return { routes, topLanes, bottomLanes };
}

function assignRouteLanes(candidates: EdgeRouteCandidate[], routes: Map<number, FlowRoute>): number {
    const laneEnds: number[] = [];
    candidates.sort(
        (left, right) =>
            left.startLevel - right.startLevel || left.endLevel - right.endLevel || left.edgeIndex - right.edgeIndex,
    );
    for (const candidate of candidates) {
        let lane = laneEnds.findIndex((endLevel) => endLevel < candidate.startLevel);
        if (lane === -1) {
            lane = laneEnds.length;
            laneEnds.push(candidate.endLevel);
        } else {
            laneEnds[lane] = candidate.endLevel;
        }
        routes.set(candidate.edgeIndex, { side: candidate.side, lane });
    }
    return laneEnds.length;
}

function levelHeight(labels: readonly string[], heights: ReadonlyMap<string, number>): number {
    return (
        labels.reduce((total, label) => total + (heights.get(label) ?? 52), 0) +
        Math.max(0, labels.length - 1) * VERTICAL_GAP
    );
}

function calculateLevelsPerRow(chartWidth: number, nodeWidth: number): number {
    const availableWidth = chartWidth - HORIZONTAL_PADDING * 2;
    return Math.max(1, Math.floor((availableWidth + HORIZONTAL_GAP) / (nodeWidth + HORIZONTAL_GAP)));
}

function createRows(
    levels: readonly string[][],
    heights: ReadonlyMap<string, number>,
    levelsPerRow: number,
    routeMargin: number,
): FlowRow[] {
    const rows: FlowRow[] = [];
    let top = 0;
    for (let firstLevel = 0; firstLevel < levels.length; firstLevel += levelsPerRow) {
        const rowLevels = levels.slice(firstLevel, firstLevel + levelsPerRow);
        const contentHeight = Math.max(...rowLevels.map((labels) => levelHeight(labels, heights)), 0);
        const bottom = top + contentHeight + routeMargin * 2;
        rows.push({ levels: rowLevels, top, bottom });
        top = bottom + ROW_GAP;
    }
    if (rows.length === 1) {
        rows[0]!.bottom = Math.max(300, rows[0]!.bottom);
    }
    return rows;
}

function createPositions(
    rows: readonly FlowRow[],
    heights: ReadonlyMap<string, number>,
    nodeWidth: number,
    layoutWidth: number,
    levelsPerRow: number,
    routeMargin: number,
): Map<string, { row: number; x: number; y: number; rowTop: number; rowBottom: number }> {
    const positions = new Map<string, { row: number; x: number; y: number; rowTop: number; rowBottom: number }>();
    const columnCount = Math.max(1, levelsPerRow - 1);
    const columnWidth = (layoutWidth - nodeWidth - HORIZONTAL_PADDING * 2) / columnCount;

    for (const [rowIndex, row] of rows.entries()) {
        for (const [columnIndex, labels] of row.levels.entries()) {
            const physicalColumn = rowIndex % 2 === 0 ? columnIndex : levelsPerRow - columnIndex - 1;
            const contentHeight = levelHeight(labels, heights);
            const x =
                levelsPerRow === 1 ? (layoutWidth - nodeWidth) / 2 : HORIZONTAL_PADDING + physicalColumn * columnWidth;
            const availableHeight = row.bottom - row.top - routeMargin * 2;
            let y = row.top + routeMargin + Math.max(0, (availableHeight - contentHeight) / 2);
            for (const label of labels) {
                positions.set(label, { row: rowIndex, x, y, rowTop: row.top, rowBottom: row.bottom });
                y += (heights.get(label) ?? 52) + VERTICAL_GAP;
            }
        }
    }
    return positions;
}

function createPortAssignments(
    edges: readonly VisualFlowEdge[],
    layoutNodes: ReadonlyMap<string, FlowLayoutNode>,
    connections: ReadonlyMap<string, NodeConnections>,
): Map<number, { sourcePortY: number; targetPortY: number }> {
    const ports = new Map<number, { sourcePortY: number; targetPortY: number }>();
    for (const [label, connection] of connections.entries()) {
        const current = layoutNodes.get(label);
        if (!current) {
            continue;
        }
        connection.outgoing.sort((left, right) => compareEdgeTarget(edges[left]!, edges[right]!, layoutNodes));
        connection.incoming.sort((left, right) => compareEdgeSource(edges[left]!, edges[right]!, layoutNodes));
        for (const [index, edgeIndex] of connection.outgoing.entries()) {
            const currentPorts = ports.get(edgeIndex) ?? { sourcePortY: 0, targetPortY: 0 };
            currentPorts.sourcePortY = current.y + (current.height * (index + 1)) / (connection.outgoing.length + 1);
            ports.set(edgeIndex, currentPorts);
        }
        for (const [index, edgeIndex] of connection.incoming.entries()) {
            const currentPorts = ports.get(edgeIndex) ?? { sourcePortY: 0, targetPortY: 0 };
            currentPorts.targetPortY = current.y + (current.height * (index + 1)) / (connection.incoming.length + 1);
            ports.set(edgeIndex, currentPorts);
        }
    }
    return ports;
}

function compareEdgeTarget(
    left: VisualFlowEdge,
    right: VisualFlowEdge,
    layoutNodes: ReadonlyMap<string, FlowLayoutNode>,
): number {
    const leftTarget = layoutNodes.get(left.to);
    const rightTarget = layoutNodes.get(right.to);
    return (leftTarget?.y ?? 0) - (rightTarget?.y ?? 0);
}

function compareEdgeSource(
    left: VisualFlowEdge,
    right: VisualFlowEdge,
    layoutNodes: ReadonlyMap<string, FlowLayoutNode>,
): number {
    const leftSource = layoutNodes.get(left.from);
    const rightSource = layoutNodes.get(right.from);
    return (leftSource?.y ?? 0) - (rightSource?.y ?? 0);
}

function crossRowEdgePath(edge: FlowLayoutEdge): string {
    const startX = edge.source.x + edge.source.width / 2;
    const endX = edge.target.x + edge.target.width / 2;
    const startY = crossRowStartY(edge);
    const endY = crossRowEndY(edge);
    const direction = endY >= startY ? 1 : -1;
    const controlDistance = Math.max(28, Math.abs(endY - startY) * 0.45);
    return `M${startX},${startY} C${startX},${startY + direction * controlDistance} ${endX},${endY - direction * controlDistance} ${endX},${endY}`;
}

function crossRowStartY(edge: FlowLayoutEdge): number {
    return edge.target.row > edge.source.row ? edge.source.y + edge.source.height + 6 : edge.source.y - 6;
}

function crossRowEndY(edge: FlowLayoutEdge): number {
    return edge.target.row > edge.source.row ? edge.target.y - 10 : edge.target.y + edge.target.height + 10;
}

function flowRouteY(edge: FlowLayoutEdge, route: FlowRoute): number {
    const laneGap = 18;
    return route.side === "top"
        ? edge.source.rowTop + 36 + route.lane * laneGap
        : edge.source.rowBottom - 36 - route.lane * laneGap;
}

function rectanglesOverlap(
    left: { left: number; right: number; top: number; bottom: number },
    right: { left: number; right: number; top: number; bottom: number },
): boolean {
    return left.left < right.right && left.right > right.left && left.top < right.bottom && left.bottom > right.top;
}
