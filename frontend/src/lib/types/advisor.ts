import type { PortfolioSummary, Position } from "./portfolio";
import type { VisualDirective } from "../visuals/types";

/**
 * An inline directive embedded in an assistant message via a ```directive fenced YAML document.
 * The model places it in its prose; the frontend renders the matching widget in that position.
 * Discriminated by `type`. `instrumentId` / `instrumentIds` carry canonical ids (TYPE.code).
 *
 * Two current families: by-reference (chart/instrument/portfolio/calendar/compare carry only an id;
 * the widget fetches its own data) and visual by-value (visual carries inline data). Top-level
 * timeline/steps/diagram variants remain only to render historical messages.
 */
export type ChatDirective =
    | { type: "chart"; instrumentId: string; period?: string }
    | { type: "instrument"; instrumentId: string }
    | { type: "portfolio" }
    | { type: "calendar"; instrumentId: string }
    | { type: "compare"; instrumentIds: string[]; period?: string }
    | { type: "timeline"; items: TimelineItem[] }
    | { type: "steps"; current?: number; items: StepItem[] }
    | { type: "diagram"; title?: string; nodes: DiagramNode[]; edges: DiagramEdge[] }
    | VisualDirective;

export type DiagramTag = "primary" | "secondary" | "info" | "success" | "warning" | "danger";

/** One node in a controlled graph directive. Visual styling is owned by the frontend. */
export interface DiagramNode {
    id: string;
    label: string;
    detail?: string;
    tag?: DiagramTag;
}

/** One relationship between two controlled graph nodes. */
export interface DiagramEdge {
    from: string;
    to: string;
    label?: string;
}

/** One event on a generic vertical timeline. `link`, when set, makes the item clickable. */
export interface TimelineItem {
    time: string;
    title: string;
    detail?: string;
    tag?: string;
    link?: string;
}

/** One step in a generic process list. `status` drives the marker (done/active/pending). */
export interface StepItem {
    title: string;
    detail?: string;
    status?: "done" | "active" | "pending";
}

export interface ConversationView {
    id: string;
    userId: number;
    title: string;
    createdAt: string;
    updatedAt: string;
    pinned: boolean;
}

export interface ContentBlock {
    type: "text" | "thinking" | "tool_call" | "tool_result";
    text?: string;
    toolCallId?: string;
    toolName?: string;
    toolArgs?: string;
    toolResult?: string;
    isError?: boolean;
}

export interface ChatMessageContent {
    blocks: ContentBlock[];
}

export interface TokenUsage {
    modelResourceId?: string;
    inputTokens?: number;
    outputTokens?: number;
    totalTokens?: number;
    incomplete?: boolean;
}

export interface ContextUsage {
    tokens?: number | null;
    estimated: boolean;
}

export interface ChatMessageView {
    id: string;
    conversationId: string;
    role: "user" | "assistant";
    content: ChatMessageContent;
    createdAt: string;
    // Conversation-tree / edit-branch metadata. Sibling user messages sharing a parentId are the edit
    // versions of one turn; activeChildId is the selected child; onActivePath marks the rows currently
    // shown (the chain selected through every branch point).
    parentId: string | null;
    activeChildId: string | null;
    onActivePath: boolean;
    // Token usage of the turn (assistant rows only; null for user rows), for billing and accounting.
    usage?: TokenUsage | null;
}

export interface DirectiveSnapshot {
    messageId: string;
    directiveIndex: number;
    cardType: string;
    schemaVersion: number;
    data: DirectiveSnapshotData;
    createdAt: string;
}

export type DirectiveSnapshotData = TemporalDirectiveSnapshotData | PortfolioDirectiveSnapshotData;

export interface TemporalDirectiveSnapshotData {
    mode: "AS_OF";
    asOf: string;
    asOfDate: string;
}

export interface PortfolioDirectiveSnapshotData {
    mode: "PORTFOLIO";
    summary: PortfolioSummary;
    positions: Position[];
}

// Active model name and its context window in tokens, for the context usage display.
export interface ModelInfo {
    modelName: string;
    contextWindow: number;
}

// A user-visible configured model profile.
export interface ModelProfile {
    resourceId: string;
    order: number;
    isDefault: boolean;
    labels: Record<string, string>;
    contextWindow: number;
}
