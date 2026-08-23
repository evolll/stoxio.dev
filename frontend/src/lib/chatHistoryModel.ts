// Pure chat-history to render-model mapping. Extracted from useChatPanel so the admin trace view
// and the normal chat panel use the exact same turn/segment construction logic.
import type { AskAnswer, AskQuestion } from "@/lib/services/advisor.service";
import type { ChatMessageView } from "@/lib/types";

export interface ChatTextMessage {
    type: "text";
    role: "assistant";
    text: string;
    messageId?: string;
}

export interface ChatThinkingMessage {
    type: "thinking";
    text: string;
}

export interface ChatToolMessage {
    type: "tool";
    name: string;
    phase: "start" | "end";
    args?: string;
    resultPreview?: string;
}

export interface ChatAskMessage {
    type: "ask";
    askId: string;
    questions: AskQuestion[];
    answers?: AskAnswer[];
}

export type ChatResponseMessage = ChatTextMessage | ChatThinkingMessage | ChatToolMessage | ChatAskMessage;

export interface ChatTurnVersion {
    userText: string;
    userContext?: string;
    response: ChatResponseMessage[];
    messageId?: string;
    parentId?: string | null;
}

export interface ChatTurn {
    versions: ChatTurnVersion[];
    active: number;
}

export type ChatResponseSegment =
    | { kind: "text"; text: string; messageId?: string }
    | { kind: "process"; steps: (ChatThinkingMessage | ChatToolMessage)[] }
    | { kind: "ask"; ask: ChatAskMessage };

const ROOT_HISTORY_KEY = "__root__";

export function buildTurnsFromHistory(history: ChatMessageView[]): ChatTurn[] {
    const groups = new Map<string, ChatMessageView[]>();
    for (const message of history) {
        if (message.role !== "user") {
            continue;
        }
        const key = groupKey(message);
        const list = groups.get(key) ?? [];
        list.push(message);
        groups.set(key, list);
    }
    for (const list of groups.values()) {
        list.sort((left, right) => left.createdAt.localeCompare(right.createdAt));
    }

    const result: ChatTurn[] = [];
    let current = history.find(
        (message) => message.role === "user" && message.parentId == null && message.onActivePath,
    );
    const visited = new Set<string>();
    while (current && !visited.has(current.id)) {
        visited.add(current.id);
        result.push(turnFor(current, groups, history));
        const assistant = activeAssistantOf(current, history);
        current = assistant ? nextActiveUser(assistant, history) : undefined;
    }
    return result;
}

export function groupResponse(response: ChatResponseMessage[]): ChatResponseSegment[] {
    const segments: ChatResponseSegment[] = [];
    let group: (ChatThinkingMessage | ChatToolMessage)[] = [];

    function flush() {
        if (group.length > 0) {
            segments.push({ kind: "process", steps: group });
            group = [];
        }
    }

    for (const message of response) {
        if (message.type === "text") {
            flush();
            segments.push({ kind: "text", text: message.text, messageId: message.messageId });
        } else if (message.type === "ask") {
            flush();
            segments.push({ kind: "ask", ask: message });
        } else {
            group.push(message);
        }
    }
    flush();
    return segments;
}

export function mapAssistantBlocks(message: ChatMessageView): ChatResponseMessage[] {
    const result: ChatResponseMessage[] = [];
    const blocks = message.content.blocks;
    let index = 0;
    while (index < blocks.length) {
        const block = blocks[index];
        switch (block.type) {
            case "thinking":
                if (block.text) {
                    result.push({ type: "thinking", text: block.text });
                }
                break;
            case "tool_call": {
                const next = blocks[index + 1];
                const preview = next?.type === "tool_result" ? next.toolResult : undefined;
                if (isAskToolName(block.toolName)) {
                    const ask = parseAskMessage(
                        block.toolArgs,
                        next?.type === "tool_result" ? next.toolResult : undefined,
                    );
                    if (ask) {
                        result.push(ask);
                        if (next?.type === "tool_result") {
                            index += 1;
                        }
                        break;
                    }
                }
                result.push({
                    type: "tool",
                    name: block.toolName ?? "",
                    phase: "end",
                    args: block.toolArgs,
                    resultPreview: preview,
                });
                if (next?.type === "tool_result") {
                    index += 1;
                }
                break;
            }
            case "tool_result":
                break;
            case "text":
                if (block.text) {
                    result.push({ type: "text", role: "assistant", text: block.text, messageId: message.id });
                }
                break;
        }
        index += 1;
    }
    return result;
}

function groupKey(message: ChatMessageView): string {
    return message.parentId ?? ROOT_HISTORY_KEY;
}

function activeAssistantOf(userMessage: ChatMessageView, history: ChatMessageView[]): ChatMessageView | undefined {
    return history.find(
        (message) => message.role === "assistant" && message.parentId === userMessage.id && message.onActivePath,
    );
}

function nextActiveUser(assistant: ChatMessageView, history: ChatMessageView[]): ChatMessageView | undefined {
    return history.find(
        (message) => message.role === "user" && message.parentId === assistant.id && message.onActivePath,
    );
}

function turnFor(
    activeUser: ChatMessageView,
    groups: Map<string, ChatMessageView[]>,
    history: ChatMessageView[],
): ChatTurn {
    const group = groups.get(groupKey(activeUser)) ?? [activeUser];
    const versions = group.map((userMessage) => {
        const assistant = history.find(
            (message) => message.role === "assistant" && message.parentId === userMessage.id,
        );
        return {
            userText: userTextOf(userMessage),
            response: assistant ? mapAssistantBlocks(assistant) : [],
            messageId: userMessage.id,
            parentId: userMessage.parentId,
        };
    });
    const active = Math.max(
        0,
        group.findIndex((userMessage) => userMessage.id === activeUser.id),
    );
    return { versions, active };
}

function userTextOf(message: ChatMessageView): string {
    return message.content.blocks
        .filter((block) => block.type === "text" && block.text)
        .map((block) => block.text)
        .join("");
}

function parseAskMessage(args: string | undefined, result: string | undefined): ChatAskMessage | null {
    if (!args) {
        return null;
    }
    try {
        const parsed = JSON.parse(args) as { askId?: unknown; questions?: unknown };
        if (!Array.isArray(parsed.questions)) {
            return null;
        }
        return {
            type: "ask",
            askId: typeof parsed.askId === "string" ? parsed.askId : "",
            questions: parseQuestions(parsed.questions),
            answers: parseAnswers(result),
        };
    } catch {
        return null;
    }
}

function isAskToolName(name: string | undefined): boolean {
    return name === "user_ask" || name === "askUser";
}

function parseQuestions(rawQuestions: unknown[]): AskQuestion[] {
    return rawQuestions.filter(isQuestionLike).map((question, index) => ({
        id: typeof question.id === "string" && question.id.length > 0 ? question.id : `question-${index + 1}`,
        question: question.question,
        inputType: question.inputType ?? "SINGLE",
        options: Array.isArray(question.options) ? question.options : [],
        allowCustom: question.allowCustom === true,
        placeholder: question.placeholder,
    }));
}

function isQuestionLike(question: unknown): question is AskQuestion {
    return Boolean(question) && typeof (question as { question?: unknown }).question === "string";
}

function parseAnswers(result: string | undefined): AskAnswer[] | undefined {
    if (!result) {
        return undefined;
    }
    try {
        const parsed = JSON.parse(result) as { answers?: unknown };
        if (!Array.isArray(parsed.answers)) {
            return [];
        }
        return parsed.answers.filter(isAnswerLike).map((answer) => ({
            questionId: answer.questionId,
            selectedLabels: Array.isArray(answer.selectedLabels) ? answer.selectedLabels : [],
            text: answer.text,
        }));
    } catch {
        return undefined;
    }
}

function isAnswerLike(answer: unknown): answer is AskAnswer {
    return Boolean(answer) && typeof (answer as { questionId?: unknown }).questionId === "string";
}
