import { getStoredToken } from "../api";
import { apiUrl } from "@/lib/runtimeConfig";

/**
 * A server-pushed event for the current user, discriminated by `type`. Mirrors the backend
 * ServerEvent sealed interface; add a variant here when the backend adds an event subtype.
 */
export type ServerEvent = { type: "generating"; conversationIds: string[] };

type ServerEventHandler = (event: ServerEvent) => void;

/**
 * Single per-user server event stream. Opens one SSE connection to `/events`, parses the
 * `data:` JSON frames, and dispatches each event to handlers registered by `type`. Reconnects with
 * backoff if the connection drops. One connection carries every push feature, so a new event type is
 * handled by registering a handler, not by opening another stream.
 */
class UserEventStream {
    private handlers = new Map<string, Set<ServerEventHandler>>();
    private abort: AbortController | null = null;
    private started = false;
    private retryMs = INITIAL_RETRY_MS;

    on(type: ServerEvent["type"], handler: ServerEventHandler): () => void {
        const set = this.handlers.get(type) ?? new Set();
        set.add(handler);
        this.handlers.set(type, set);
        return () => set.delete(handler);
    }

    // Idempotent: opens the stream once. Safe to call from multiple views on mount.
    start() {
        if (this.started) {
            return;
        }
        this.started = true;
        void this.connect();
    }

    stop() {
        this.started = false;
        this.abort?.abort();
        this.abort = null;
    }

    private async connect() {
        while (this.started) {
            this.abort = new AbortController();
            try {
                const token = getStoredToken();
                const res = await fetch(apiUrl("/events"), {
                    method: "GET",
                    headers: {
                        Accept: "text/event-stream",
                        ...(token ? { Authorization: `Bearer ${token}` } : {}),
                    },
                    signal: this.abort.signal,
                });
                if (!res.ok || !res.body) {
                    throw new Error(`HTTP ${res.status}`);
                }
                this.retryMs = INITIAL_RETRY_MS;
                await this.read(res.body.getReader());
            } catch {
                // fall through to backoff and retry
            }
            if (!this.started) {
                return;
            }
            await delay(this.retryMs);
            this.retryMs = Math.min(this.retryMs * 2, MAX_RETRY_MS);
        }
    }

    private async read(reader: ReadableStreamDefaultReader<Uint8Array>) {
        const decoder = new TextDecoder();
        let buffer = "";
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
                if (line.startsWith("data:")) {
                    this.dispatch(line.slice(5));
                }
            }
        }
    }

    private dispatch(json: string) {
        if (!json.trim()) {
            return;
        }
        try {
            const event = JSON.parse(json) as ServerEvent;
            this.handlers.get(event.type)?.forEach((handler) => handler(event));
        } catch {
            // ignore malformed frame
        }
    }
}

function delay(ms: number): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, ms));
}

const INITIAL_RETRY_MS = 1_000;
const MAX_RETRY_MS = 30_000;

// Singleton: the whole app shares one user event stream.
export const userEventStream = new UserEventStream();
