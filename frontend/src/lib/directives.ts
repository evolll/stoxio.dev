import { parseDocument } from "yaml";
import type { ChatDirective, DiagramEdge, DiagramNode, DiagramTag, StepItem, TimelineItem } from "./types";
import { parseVisualDirective } from "./visuals/parser";

/**
 * A parsed segment of an assistant message: either a run of markdown prose, or an inline directive
 * widget that was embedded in the text via a directive fenced block.
 */
export type MessageSegment =
    | { kind: "markdown"; text: string }
    | { kind: "directive"; directive: ChatDirective }
    | { kind: "invalid-directive"; title?: string };

interface DirectiveFence {
    start: number;
    end: number;
    body: string;
}

/**
 * Splits an assistant message into ordered markdown / directive segments so each embedded widget
 * renders exactly where the model placed it.
 *
 * Streaming-safe: a trailing directive fence that has not been closed yet is withheld, so a
 * half-arrived directive document is never shown as raw text or parsed early.
 */
export function parseMessageSegments(text: string): MessageSegment[] {
    if (!text) {
        return [];
    }
    const segments: MessageSegment[] = [];
    let cursor = 0;
    let next = nextFence(text, cursor);
    while (next) {
        pushMarkdown(segments, text.slice(cursor, next.start));
        const directive = parseDirective(next.body);
        if (directive) {
            segments.push({ kind: "directive", directive });
        } else {
            const title = invalidDirectiveTitle(next.body);
            segments.push({ kind: "invalid-directive", ...(title ? { title } : {}) });
        }
        cursor = next.end;
        next = nextFence(text, cursor);
    }
    pushMarkdown(segments, closedTail(text, cursor));
    return segments;
}

function nextFence(text: string, from: number): DirectiveFence | null {
    const openingStart = text.indexOf(DIRECTIVE_OPENER, from);
    if (openingStart < 0) {
        return null;
    }
    const bodyStart = text.indexOf("\n", openingStart);
    if (bodyStart < 0) {
        return null;
    }
    const closingStart = closingFenceIndex(text, bodyStart + 1);
    if (closingStart < 0) {
        return null;
    }
    const closingEnd = closingStart + FENCE_CLOSING.length;
    return {
        start: openingStart,
        end: closingEnd,
        body: text.slice(bodyStart + 1, closingStart),
    };
}

function closingFenceIndex(text: string, from: number): number {
    let cursor = from;
    while (cursor < text.length) {
        const lineEnd = text.indexOf("\n", cursor);
        const end = lineEnd < 0 ? text.length : lineEnd;
        if (text.slice(cursor, end).trim() === FENCE_CLOSING) {
            return cursor;
        }
        if (lineEnd < 0) {
            return -1;
        }
        cursor = lineEnd + 1;
    }
    return -1;
}

function closedTail(text: string, from: number): string {
    const tail = text.slice(from);
    const openIndex = tail.indexOf(DIRECTIVE_OPENER);
    if (openIndex < 0) {
        return tail;
    }
    return tail.slice(0, openIndex);
}

function pushMarkdown(segments: MessageSegment[], text: string): void {
    if (text.trim().length === 0) {
        return;
    }
    segments.push({ kind: "markdown", text });
}

function parseDirective(body: string): ChatDirective | null {
    const value = parseDirectiveDocument(body);
    if (!value) {
        return null;
    }
    const type = stringField(value, "type");
    switch (type) {
        case "chart":
            return chartDirective(value);
        case "instrument":
            return instrumentDirective(value);
        case "portfolio":
            return { type: "portfolio" };
        case "calendar":
            return calendarDirective(value);
        case "compare":
            return compareDirective(value);
        case "timeline":
            return timelineDirective(value);
        case "steps":
            return stepsDirective(value);
        case "diagram":
            return diagramDirective(value);
        case "visual":
            return parseVisualDirective(value);
        default:
            return null;
    }
}

function invalidDirectiveTitle(body: string): string | null {
    const value = parseDirectiveDocument(body);
    if (!value) {
        return null;
    }
    const header = value.header;
    if (isDirectiveObject(header)) {
        return stringField(header, "title");
    }
    return stringField(value, "title");
}

function chartDirective(value: DirectiveObject): ChatDirective | null {
    const instrumentId = stringField(value, "instrumentId");
    if (!instrumentId) {
        return null;
    }
    return {
        type: "chart",
        instrumentId,
        period: optionalStringField(value, "period"),
    };
}

function instrumentDirective(value: DirectiveObject): ChatDirective | null {
    const instrumentId = stringField(value, "instrumentId");
    if (!instrumentId) {
        return null;
    }
    return {
        type: "instrument",
        instrumentId,
    };
}

function calendarDirective(value: DirectiveObject): ChatDirective | null {
    const instrumentId = stringField(value, "instrumentId");
    if (!instrumentId) {
        return null;
    }
    return {
        type: "calendar",
        instrumentId,
    };
}

function compareDirective(value: DirectiveObject): ChatDirective | null {
    const instrumentIds = stringArrayField(value, "instrumentIds");
    if (instrumentIds.length === 0) {
        return null;
    }
    return {
        type: "compare",
        instrumentIds,
        period: optionalStringField(value, "period"),
    };
}

function timelineDirective(value: DirectiveObject): ChatDirective {
    return {
        type: "timeline",
        items: objectArrayField(value, "items")
            .map(timelineItem)
            .filter((item): item is TimelineItem => item !== null),
    };
}

function timelineItem(value: DirectiveObject): TimelineItem | null {
    const time = stringField(value, "time");
    const title = stringField(value, "title");
    if (!time || !title) {
        return null;
    }
    return {
        time,
        title,
        detail: optionalStringField(value, "detail"),
        tag: optionalStringField(value, "tag"),
        link: optionalStringField(value, "link"),
    };
}

function stepsDirective(value: DirectiveObject): ChatDirective {
    return {
        type: "steps",
        current: numberField(value, "current"),
        items: objectArrayField(value, "items")
            .map(stepItem)
            .filter((item): item is StepItem => item !== null),
    };
}

function stepItem(value: DirectiveObject): StepItem | null {
    const title = stringField(value, "title");
    if (!title) {
        return null;
    }
    return {
        title,
        detail: optionalStringField(value, "detail"),
        status: stepStatusField(value, "status"),
    };
}

function diagramDirective(value: DirectiveObject): ChatDirective {
    return {
        type: "diagram",
        title: optionalStringField(value, "title"),
        nodes: objectArrayField(value, "nodes")
            .map(diagramNode)
            .filter((node): node is DiagramNode => node !== null),
        edges: objectArrayField(value, "edges")
            .map(diagramEdge)
            .filter((edge): edge is DiagramEdge => edge !== null),
    };
}

function diagramNode(value: DirectiveObject): DiagramNode | null {
    const id = stringField(value, "id");
    const label = stringField(value, "label");
    if (!id || !label) {
        return null;
    }
    return {
        id,
        label,
        detail: optionalStringField(value, "detail"),
        tag: diagramTagField(value, "tag"),
    };
}

function diagramEdge(value: DirectiveObject): DiagramEdge | null {
    const from = stringField(value, "from");
    const to = stringField(value, "to");
    if (!from || !to) {
        return null;
    }
    return {
        from,
        to,
        label: optionalStringField(value, "label"),
    };
}

function parseDirectiveDocument(body: string): DirectiveObject | null {
    const trimmed = body.trim();
    if (!trimmed) {
        return null;
    }
    try {
        const document = parseDocument(trimmed, {
            version: "1.2",
            uniqueKeys: true,
        });
        if (document.errors.length === 0 && document.warnings.length === 0) {
            return directiveObjectFromDocument(document);
        }
        // Duplicate keys are recoverable at the node level: YAML keeps the last value, then
        // the visual parser validates that child and places a local fallback when its fields fail.
        if (document.warnings.length > 0 || document.errors.some((error) => error.code !== "DUPLICATE_KEY")) {
            return null;
        }
        const recovered = parseDocument(trimmed, {
            version: "1.2",
            uniqueKeys: false,
        });
        if (recovered.errors.length > 0 || recovered.warnings.length > 0) {
            return null;
        }
        return directiveObjectFromDocument(recovered);
    } catch {
        return null;
    }
}

function directiveObjectFromDocument(document: ReturnType<typeof parseDocument>): DirectiveObject | null {
    const parsed = document.toJS({ maxAliasCount: 0 }) as DirectiveValue;
    return isDirectiveObject(parsed) ? parsed : null;
}

function objectArrayField(value: DirectiveObject, field: string): DirectiveObject[] {
    const fieldValue = value[field];
    return Array.isArray(fieldValue) ? fieldValue.filter(isDirectiveObject) : [];
}

function stringArrayField(value: DirectiveObject, field: string): string[] {
    const fieldValue = value[field];
    return Array.isArray(fieldValue) ? fieldValue.filter(isNonEmptyString) : [];
}

function stringField(value: DirectiveObject, field: string): string | null {
    const fieldValue = value[field];
    return isNonEmptyString(fieldValue) ? fieldValue : null;
}

function optionalStringField(value: DirectiveObject, field: string): string | undefined {
    return stringField(value, field) ?? undefined;
}

function numberField(value: DirectiveObject, field: string): number | undefined {
    const fieldValue = value[field];
    return typeof fieldValue === "number" && Number.isFinite(fieldValue) ? fieldValue : undefined;
}

function stepStatusField(value: DirectiveObject, field: string): StepItem["status"] {
    const fieldValue = value[field];
    return fieldValue === "done" || fieldValue === "active" || fieldValue === "pending" ? fieldValue : undefined;
}

function diagramTagField(value: DirectiveObject, field: string): DiagramTag | undefined {
    const fieldValue = value[field];
    return fieldValue === "primary" ||
        fieldValue === "secondary" ||
        fieldValue === "info" ||
        fieldValue === "success" ||
        fieldValue === "warning" ||
        fieldValue === "danger"
        ? fieldValue
        : undefined;
}

function isDirectiveObject(value: DirectiveValue | undefined): value is DirectiveObject {
    return value !== null && typeof value === "object" && !Array.isArray(value);
}

function isNonEmptyString(value: DirectiveValue | undefined): value is string {
    return typeof value === "string" && value.length > 0;
}

type DirectiveObject = {
    readonly [key: string]: DirectiveValue | undefined;
};

type DirectiveValue = string | number | boolean | null | DirectiveObject | DirectiveValue[];

const DIRECTIVE_OPENER = "```directive";
const FENCE_CLOSING = "```";
