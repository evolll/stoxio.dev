import axios, { type AxiosInstance, type AxiosResponse, type InternalAxiosRequestConfig } from "axios";
import type { ApiEnvelope } from "./types";
import i18n from "@/i18n";
import { getApiBaseUrl } from "@/lib/runtimeConfig";

// Unified backend success code.
const SUCCESS_CODE = "00000";
const TOKEN_KEY = "stoxio_token";

export function getStoredToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
}

export function setStoredToken(token: string | null) {
    if (token) {
        localStorage.setItem(TOKEN_KEY, token);
    } else localStorage.removeItem(TOKEN_KEY);
}

// Error thrown when the envelope status is not the success code.
export class ApiError extends Error {
    code: string;
    constructor(code: string, message: string) {
        super(message);
        this.name = "ApiError";
        this.code = code;
    }
}

const api: AxiosInstance = axios.create({
    baseURL: getApiBaseUrl(),
    timeout: 20000,
    headers: { "Content-Type": "application/json" },
});

// Inject the bearer token from storage (kept in sync by the auth store).
api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
    const token = getStoredToken();
    if (token) {
        config.headers.set("Authorization", `Bearer ${token}`);
    }
    // Forward the active locale so the backend can localize responses/errors.
    config.headers.set("Accept-Language", i18n.global.locale.value);
    return config;
});

// Unwrap the unified envelope { code, message, data }: return data on success, throw otherwise.
api.interceptors.response.use(
    (response: AxiosResponse<ApiEnvelope<unknown>>) => {
        const body = response.data;
        // Some endpoints (e.g. health) may not be enveloped; pass through.
        if (body && typeof body === "object" && "code" in body) {
            if (body.code === SUCCESS_CODE) {
                // Replace payload with unwrapped data for callers.
                response.data = body.data as never;
                return response;
            }
            throw new ApiError(body.code, body.message || "Request failed");
        }
        return response;
    },
    (error) => {
        // Surface a clean message for transport-level errors.
        const message = error?.response?.data?.message || error?.message || "Network error";
        return Promise.reject(new ApiError(error?.response?.status?.toString() ?? "ERR", message));
    },
);

// Typed helpers returning the unwrapped data directly.

/** Per-call options for {@link apiGet}. */
export interface ApiGetOptions {
    /** Skip both the in-flight dedup and the TTL cache for this call (always hits the network). */
    noCache?: boolean;
    /** Override the cache time-to-live in milliseconds for this call. */
    ttl?: number;
    /** Abort this caller's request when its owning reactive effect is invalidated. */
    signal?: AbortSignal;
}

// ── GET dedup + short-TTL cache ──────────────────────────────────────────────
// Many components mount independently and request the same data (portfolio
// summary/positions, the same quote in several cards, a news category on every
// page). Two coordinated layers cut the redundant traffic without touching call
// sites:
//   1. In-flight dedup: concurrent identical GETs share one promise.
//   2. Short-TTL micro-cache: an identical GET within the TTL returns the last
//      result instead of re-fetching.
// Both are keyed on method + url + params. Any write (POST/PUT/DELETE) clears the
// cache so a mutation is never masked by a stale read, and callers that must
// bypass (e.g. a forced refresh after a preference change) pass `noCache`.
const DEFAULT_CACHE_TTL = 8000;
const MAX_RESPONSE_CACHE_ENTRIES = 256;

interface CacheEntry {
    data: unknown;
    expiry: number;
}

const inFlight = new Map<string, Promise<unknown>>();
const responseCache = new Map<string, CacheEntry>();

function cacheKey(url: string, params?: Record<string, unknown>): string {
    return `GET ${url} ${params ? JSON.stringify(params) : ""}`;
}

/** Clears every cached GET result and in-flight entry. Call after a change that
 * invalidates preference-scoped responses (e.g. switching display currency,
 * where the server converts amounts but the URL carries no currency param). */
export function clearApiCache() {
    responseCache.clear();
    inFlight.clear();
}

export async function apiGet<T>(url: string, params?: Record<string, unknown>, options?: ApiGetOptions): Promise<T> {
    if (options?.noCache) {
        const res = await api.get<T>(url, { params, signal: options.signal });
        return res.data;
    }

    const key = cacheKey(url, params);
    const now = Date.now();

    const cached = responseCache.get(key);
    if (cached && cached.expiry > now) {
        touchResponseCache(key, cached);
        return await abortable(Promise.resolve(cached.data as T), options?.signal);
    }
    if (cached) {
        responseCache.delete(key);
    }

    const pending = inFlight.get(key);
    if (pending) {
        return await abortable(pending as Promise<T>, options?.signal);
    }

    const ttl = options?.ttl ?? DEFAULT_CACHE_TTL;
    const request = api
        .get<T>(url, { params })
        .then((res) => {
            rememberResponseCache(key, { data: res.data, expiry: Date.now() + ttl });
            return res.data;
        })
        .finally(() => {
            inFlight.delete(key);
        });

    inFlight.set(key, request);
    return await abortable(request, options?.signal);
}

function rememberResponseCache(key: string, entry: CacheEntry) {
    responseCache.delete(key);
    responseCache.set(key, entry);
    while (responseCache.size > MAX_RESPONSE_CACHE_ENTRIES) {
        const oldestKey = responseCache.keys().next().value;
        if (oldestKey === undefined) {
            return;
        }
        responseCache.delete(oldestKey);
    }
}

function touchResponseCache(key: string, entry: CacheEntry) {
    responseCache.delete(key);
    responseCache.set(key, entry);
}

function abortable<T>(promise: Promise<T>, signal?: AbortSignal): Promise<T> {
    if (!signal) {
        return promise;
    }
    if (signal.aborted) {
        return Promise.reject(abortError());
    }
    return new Promise<T>((resolve, reject) => {
        let settled = false;
        const cleanup = () => signal.removeEventListener("abort", onAbort);
        const onAbort = () => {
            if (settled) {
                return;
            }
            settled = true;
            cleanup();
            reject(abortError());
        };
        signal.addEventListener("abort", onAbort, { once: true });
        promise.then(
            (value) => {
                if (settled) {
                    return;
                }
                settled = true;
                cleanup();
                resolve(value);
            },
            (error) => {
                if (settled) {
                    return;
                }
                settled = true;
                cleanup();
                reject(error);
            },
        );
        if (signal.aborted) {
            onAbort();
        }
    });
}

function abortError(): DOMException {
    return new DOMException("The request was aborted.", "AbortError");
}

export async function apiPost<T>(url: string, data?: unknown): Promise<T> {
    const res = await api.post<T>(url, data);
    clearApiCache();
    return res.data;
}

export async function apiPatch<T>(url: string, data?: unknown): Promise<T> {
    const res = await api.patch<T>(url, data);
    clearApiCache();
    return res.data;
}

export async function apiPut<T>(
    url: string,
    data?: unknown,
    config?: { params?: Record<string, unknown> },
): Promise<T> {
    const res = await api.put<T>(url, data, config);
    clearApiCache();
    return res.data;
}

export async function apiDelete<T>(url: string): Promise<T> {
    const res = await api.delete<T>(url);
    clearApiCache();
    return res.data;
}

export default api;
