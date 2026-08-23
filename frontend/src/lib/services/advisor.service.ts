import { apiDelete, apiGet, apiPost, apiPut, getStoredToken } from "../api";
import type {
    ChatMessageView,
    ContextUsage,
    ConversationView,
    DirectiveSnapshot,
    ModelProfile,
    Page,
    TokenUsage,
} from "../types";
import { apiUrl } from "@/lib/runtimeConfig";

export interface ToolEvent {
    phase: "start" | "end";
    name: string;
    args?: string;
    resultPreview?: string;
}

// One option in a user_ask question, mirrored from the backend Ask event.
export interface AskOption {
    label: string;
    description?: string;
}

export type AskInputType = "SINGLE" | "MULTI" | "TEXT" | "single" | "multi" | "text";

export interface AskQuestion {
    id: string;
    question: string;
    inputType: AskInputType;
    options?: AskOption[];
    allowCustom?: boolean;
    placeholder?: string;
}

export interface AskAnswer {
    questionId: string;
    selectedLabels: string[];
    text?: string;
}

// The user_ask tool paused the turn to ask the user a structured question. The client renders a form
// and posts the selection back via `answer` to resume the conversation.
export interface AskEvent {
    askId: string;
    questions: AskQuestion[];
}

export interface StreamCallbacks {
    onToken: (chunk: string) => void;
    onThinking: (chunk: string) => void;
    onToolEvent: (event: ToolEvent) => void;
    onConversationId: (id: string) => void;
    // Token usage for the just-completed turn, from the terminal `done` event (may be absent).
    onUsage?: (usage: TokenUsage) => void;
    onContextUsage?: (usage: ContextUsage) => void;
    // The model asked the user a question; the turn pauses here until the user answers.
    onAsk?: (event: AskEvent) => void;
    onError: (error: string) => void;
    onDone: () => void;
}

// Outcome of opening a resume stream, so the caller knows whether it actually reconnected or must
// fall back to the persisted transcript.
export type ResumeResult = "streaming" | "no-active-stream" | "error";

// Reads an SSE body (our `data:` JSON frames) to completion, dispatching each event to callbacks.
// Shared by the initial chat stream and the resume stream - both speak the same event protocol.
async function readSseStream(res: Response, callbacks: StreamCallbacks) {
    const reader = res.body?.getReader();
    if (!reader) {
        callbacks.onError("No response body");
        callbacks.onDone();
        return;
    }
    const decoder = new TextDecoder();
    let buffer = "";

    const dispatch = (json: string) => {
        if (!json.trim()) {
            return;
        }
        try {
            const event = JSON.parse(json);
            switch (event.type) {
                case "token":
                    callbacks.onToken(event.text ?? "");
                    break;
                case "conversation":
                    // Sent up front so the client knows the conversation id before generation finishes.
                    callbacks.onConversationId(event.conversationId);
                    break;
                case "thinking":
                    callbacks.onThinking(event.text ?? "");
                    break;
                case "tool":
                    callbacks.onToolEvent({
                        phase: event.phase,
                        name: event.name,
                        args: event.args,
                        resultPreview: event.resultPreview,
                    });
                    break;
                case "done":
                    callbacks.onConversationId(event.conversationId);
                    if (event.usage) {
                        callbacks.onUsage?.(event.usage);
                    }
                    if (event.contextUsage) {
                        callbacks.onContextUsage?.(event.contextUsage);
                    }
                    break;
                case "ask":
                    callbacks.onAsk?.({
                        askId: event.askId,
                        questions: Array.isArray(event.questions) ? event.questions : [],
                    });
                    break;
                case "error":
                    callbacks.onError(event.message ?? "Unknown error");
                    break;
            }
        } catch {
            /* ignore malformed JSON */
        }
    };

    try {
        while (true) {
            const { done, value } = await reader.read();
            if (done) {
                break;
            }
            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split("\n");
            buffer = lines.pop() ?? "";
            for (const rawLine of lines) {
                const line = rawLine.replace(/\r$/, "");
                // Skip blank separators, SSE comments (`:`), and the `id:` lines (sequence numbers we don't
                // need on the client - a full replay reconstructs the turn from scratch).
                if (line === "" || line.startsWith(":") || line.startsWith("id:")) {
                    continue;
                }
                if (line.startsWith("data:")) {
                    dispatch(line.slice(5));
                }
            }
        }
    } catch (e) {
        callbacks.onError(e instanceof Error ? e.message : "Stream read error");
    } finally {
        try {
            buffer += decoder.decode();
        } catch {
            /* ignore */
        }
        if (buffer.trim()) {
            const trailing = buffer.replace(/\r$/, "");
            if (trailing.startsWith("data:")) {
                dispatch(trailing.slice(5));
            }
        }
        reader.releaseLock();
    }
    callbacks.onDone();
}

export const advisorApi = {
    chatStream: async (
        question: string,
        conversationId: string | undefined,
        callbacks: StreamCallbacks,
        signal?: AbortSignal,
        context?: string,
        parentMessageId?: string,
        modelResourceId?: string,
    ) => {
        const token = getStoredToken();
        const res = await fetch(apiUrl("/advisor/chat"), {
            method: "POST",
            headers: {
                "Content-Type": "application/json",
                ...(token ? { Authorization: `Bearer ${token}` } : {}),
            },
            body: JSON.stringify({
                question,
                conversationId,
                context: context || undefined,
                parentMessageId: parentMessageId || undefined,
                modelResourceId: modelResourceId || undefined,
            }),
            signal,
        });
        if (!res.ok) {
            callbacks.onError(`HTTP ${res.status}`);
            callbacks.onDone();
            return;
        }
        await readSseStream(res, callbacks);
    },

    // Answers a question batch the advisor asked via user_ask and streams the resumed turn. Same SSE
    // protocol as chatStream: answers become the user_ask tool result, not a separate user message.
    answer: async (
        conversationId: string,
        answers: AskAnswer[],
        askId: string | undefined,
        callbacks: StreamCallbacks,
        signal?: AbortSignal,
        modelResourceId?: string,
    ) => {
        const token = getStoredToken();
        const res = await fetch(apiUrl(`/advisor/conversations/${conversationId}/answer`), {
            method: "POST",
            headers: {
                "Content-Type": "application/json",
                ...(token ? { Authorization: `Bearer ${token}` } : {}),
            },
            body: JSON.stringify({ answers, askId: askId || undefined, modelResourceId: modelResourceId || undefined }),
            signal,
        });
        if (!res.ok) {
            callbacks.onError(`HTTP ${res.status}`);
            callbacks.onDone();
            return;
        }
        await readSseStream(res, callbacks);
    },

    // Reconnects to an in-progress generation and replays the whole buffered turn before continuing
    // live. Used after a full-page refresh (or any reconnect): the backend replays from the start, so
    // the caller should reset the turn's response before streaming begins. Returns 'no-active-stream'
    // on HTTP 204 (generation already finished and was swept) so the caller falls back to history.
    resumeStream: async (
        conversationId: string,
        callbacks: StreamCallbacks,
        signal?: AbortSignal,
    ): Promise<ResumeResult> => {
        const token = getStoredToken();
        let res: Response;
        try {
            res = await fetch(apiUrl(`/advisor/conversations/${conversationId}/stream?lastEventId=-1`), {
                method: "GET",
                headers: {
                    Accept: "text/event-stream",
                    ...(token ? { Authorization: `Bearer ${token}` } : {}),
                },
                signal,
            });
        } catch {
            return "error";
        }
        if (res.status === 204) {
            return "no-active-stream";
        }
        if (!res.ok) {
            return "error";
        }
        await readSseStream(res, callbacks);
        return "streaming";
    },

    // Stops an in-progress generation for a conversation. The backend cancels cooperatively and rolls
    // the turn back (soft-marked aborted, kept for audit).
    stop: (conversationId: string) => apiPost<void>(`/advisor/conversations/${conversationId}/stop`, {}),

    // Switches the active edit branch: makes [messageId] the selected version in its sibling group.
    // Returns the new full ACTIVE message tree so the client rebuilds its turns from the server's view.
    switchBranch: (conversationId: string, messageId: string) =>
        apiPost<ChatMessageView[]>(`/advisor/conversations/${conversationId}/branch`, { messageId }),

    conversations: (page = 0, size = 20) => apiGet<Page<ConversationView>>("/advisor/conversations", { page, size }),
    messages: (conversationId: string) =>
        apiGet<ChatMessageView[]>(`/advisor/conversations/${conversationId}/messages`),

    snapshots: (conversationId: string) =>
        apiGet<DirectiveSnapshot[]>(`/advisor/conversations/${conversationId}/snapshots`, undefined, { noCache: true }),

    contextUsage: (conversationId: string, modelResourceId?: string) =>
        apiGet<ContextUsage>(
            `/advisor/conversations/${conversationId}/context-usage`,
            { modelResourceId: modelResourceId || undefined },
            { noCache: true },
        ),

    // Updates a conversation's list-level attributes: rename (title) and/or pin (pinned). Only the
    // provided fields are applied.
    updateConversation: (conversationId: string, patch: { title?: string; pinned?: boolean }) =>
        apiPut<void>(`/advisor/conversations/${conversationId}`, patch),

    // Logically deletes a conversation (hidden from the list, kept server-side for audit).
    deleteConversation: (conversationId: string) => apiDelete<void>(`/advisor/conversations/${conversationId}`),

    // All enabled profiles with localized labels and context windows.
    models: () => apiGet<ModelProfile[]>("/advisor/models"),
};
