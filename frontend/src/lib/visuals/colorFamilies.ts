export interface VisualColorFamilyNode {
    label: string;
}

export interface VisualColorFamilyEdge {
    from: string;
    to: string;
    value?: number;
}

export interface VisualColorFamilyAssignments {
    familyByNode: Map<string, number>;
    variantByNode: Map<string, number>;
    depthByNode: Map<string, number>;
    familyByEdge: number[];
    variantByEdge: number[];
}

interface DirectedAssignment {
    family: number;
    depth: number;
}

interface IncomingCandidate {
    edgeIndex: number;
    assignment: DirectedAssignment;
    value: number;
}

export function directedColorFamilies<TNode extends VisualColorFamilyNode, TEdge extends VisualColorFamilyEdge>(
    nodes: readonly TNode[],
    edges: readonly TEdge[],
): VisualColorFamilyAssignments {
    const incoming = createIncomingEdges(nodes, edges);
    const assignments = new Map<string, DirectedAssignment>();
    let nextFamily = 0;

    for (const node of nodes) {
        if (incoming.get(node.label)?.length === 0) {
            assignments.set(node.label, { family: nextFamily, depth: 0 });
            nextFamily += 1;
        }
    }

    while (assignments.size < nodes.length) {
        let changed = false;
        for (const node of nodes) {
            if (assignments.has(node.label)) {
                continue;
            }
            const candidate = selectIncomingCandidate(incoming.get(node.label) ?? [], edges, assignments);
            if (!candidate) {
                continue;
            }
            assignments.set(node.label, {
                family: candidate.assignment.family,
                depth: candidate.assignment.depth + 1,
            });
            changed = true;
        }
        if (changed) {
            continue;
        }
        const remaining = nodes.find((node) => !assignments.has(node.label));
        if (!remaining) {
            break;
        }
        assignments.set(remaining.label, { family: nextFamily, depth: 0 });
        nextFamily += 1;
    }

    return createAssignments(nodes, edges, assignments);
}

export function connectedColorFamilies<TNode extends VisualColorFamilyNode, TEdge extends VisualColorFamilyEdge>(
    nodes: readonly TNode[],
    edges: readonly TEdge[],
): VisualColorFamilyAssignments {
    const nodeOrder = new Map(nodes.map((node, index) => [node.label, index]));
    const neighbors = createNeighbors(nodes, edges);
    const degreeByNode = new Map<string, number>();
    for (const node of nodes) {
        degreeByNode.set(node.label, neighbors.get(node.label)?.length ?? 0);
    }

    const assignments = new Map<string, DirectedAssignment>();
    const visited = new Set<string>();
    let nextFamily = 0;

    for (const node of nodes) {
        if (visited.has(node.label)) {
            continue;
        }
        const component = collectComponent(node.label, neighbors, visited);
        const root = selectComponentRoot(component, degreeByNode, nodeOrder);
        const queue = [root];
        const depthByNode = new Map<string, number>([[root, 0]]);
        let queueIndex = 0;
        while (queueIndex < queue.length) {
            const current = queue[queueIndex]!;
            queueIndex += 1;
            const depth = depthByNode.get(current) ?? 0;
            assignments.set(current, { family: nextFamily, depth });
            const sortedNeighbors = [...(neighbors.get(current) ?? [])].sort(
                (left, right) => (nodeOrder.get(left) ?? 0) - (nodeOrder.get(right) ?? 0),
            );
            for (const neighbor of sortedNeighbors) {
                if (depthByNode.has(neighbor)) {
                    continue;
                }
                depthByNode.set(neighbor, depth + 1);
                queue.push(neighbor);
            }
        }
        nextFamily += 1;
    }

    return createAssignments(nodes, edges, assignments);
}

function createIncomingEdges<TNode extends VisualColorFamilyNode, TEdge extends VisualColorFamilyEdge>(
    nodes: readonly TNode[],
    edges: readonly TEdge[],
): Map<string, number[]> {
    const incoming = new Map(nodes.map((node) => [node.label, [] as number[]]));
    for (const [index, edge] of edges.entries()) {
        const targets = incoming.get(edge.to);
        if (targets) {
            targets.push(index);
        }
    }
    return incoming;
}

function selectIncomingCandidate<TEdge extends VisualColorFamilyEdge>(
    edgeIndexes: readonly number[],
    edges: readonly TEdge[],
    assignments: ReadonlyMap<string, DirectedAssignment>,
): IncomingCandidate | undefined {
    let selected: IncomingCandidate | undefined;
    for (const edgeIndex of edgeIndexes) {
        const edge = edges[edgeIndex]!;
        const assignment = assignments.get(edge.from);
        if (!assignment) {
            continue;
        }
        const candidate: IncomingCandidate = {
            edgeIndex,
            assignment,
            value: edge.value ?? 0,
        };
        if (!selected || isBetterCandidate(candidate, selected)) {
            selected = candidate;
        }
    }
    return selected;
}

function isBetterCandidate(candidate: IncomingCandidate, current: IncomingCandidate): boolean {
    if (candidate.value !== current.value) {
        return candidate.value > current.value;
    }
    if (candidate.assignment.depth !== current.assignment.depth) {
        return candidate.assignment.depth < current.assignment.depth;
    }
    return candidate.edgeIndex < current.edgeIndex;
}

function createNeighbors<TNode extends VisualColorFamilyNode, TEdge extends VisualColorFamilyEdge>(
    nodes: readonly TNode[],
    edges: readonly TEdge[],
): Map<string, string[]> {
    const neighbors = new Map(nodes.map((node) => [node.label, [] as string[]]));
    for (const edge of edges) {
        const fromNeighbors = neighbors.get(edge.from);
        const toNeighbors = neighbors.get(edge.to);
        if (!fromNeighbors || !toNeighbors) {
            continue;
        }
        fromNeighbors.push(edge.to);
        toNeighbors.push(edge.from);
    }
    return neighbors;
}

function collectComponent(
    start: string,
    neighbors: ReadonlyMap<string, readonly string[]>,
    visited: Set<string>,
): string[] {
    const component: string[] = [];
    const queue = [start];
    visited.add(start);
    let queueIndex = 0;
    while (queueIndex < queue.length) {
        const current = queue[queueIndex]!;
        queueIndex += 1;
        component.push(current);
        for (const neighbor of neighbors.get(current) ?? []) {
            if (visited.has(neighbor)) {
                continue;
            }
            visited.add(neighbor);
            queue.push(neighbor);
        }
    }
    return component;
}

function selectComponentRoot(
    component: readonly string[],
    degreeByNode: ReadonlyMap<string, number>,
    nodeOrder: ReadonlyMap<string, number>,
): string {
    return [...component].sort((left, right) => {
        const degreeDifference = (degreeByNode.get(right) ?? 0) - (degreeByNode.get(left) ?? 0);
        if (degreeDifference !== 0) {
            return degreeDifference;
        }
        return (nodeOrder.get(left) ?? 0) - (nodeOrder.get(right) ?? 0);
    })[0]!;
}

function createAssignments<TNode extends VisualColorFamilyNode, TEdge extends VisualColorFamilyEdge>(
    nodes: readonly TNode[],
    edges: readonly TEdge[],
    assignments: ReadonlyMap<string, DirectedAssignment>,
): VisualColorFamilyAssignments {
    const familyByNode = new Map<string, number>();
    const variantByNode = new Map<string, number>();
    const depthByNode = new Map<string, number>();
    const siblingCounts = new Map<string, number>();

    for (const [index, node] of nodes.entries()) {
        const assignment = assignments.get(node.label) ?? { family: index, depth: 0 };
        const siblingKey = `${assignment.family}:${assignment.depth}`;
        const siblingIndex = siblingCounts.get(siblingKey) ?? 0;
        siblingCounts.set(siblingKey, siblingIndex + 1);
        familyByNode.set(node.label, assignment.family);
        variantByNode.set(node.label, assignment.depth + siblingIndex);
        depthByNode.set(node.label, assignment.depth);
    }

    const familyByEdge: number[] = [];
    const variantByEdge: number[] = [];
    for (const [index, edge] of edges.entries()) {
        const sourceFamily = familyByNode.get(edge.from);
        const sourceVariant = variantByNode.get(edge.from);
        familyByEdge[index] = sourceFamily ?? familyByNode.get(edge.to) ?? index;
        variantByEdge[index] = sourceVariant ?? variantByNode.get(edge.to) ?? 0;
    }

    return {
        familyByNode,
        variantByNode,
        depthByNode,
        familyByEdge,
        variantByEdge,
    };
}
