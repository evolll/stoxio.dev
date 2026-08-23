interface RuntimeConfig {
    apiBaseUrl?: string;
    webBaseUrl?: string;
}

declare global {
    interface Window {
        config?: RuntimeConfig;
    }
}

const DEFAULT_API_BASE_URL = "/api/v1";

export function getApiBaseUrl(): string {
    const configured = window.config?.apiBaseUrl?.trim();
    if (configured) {
        return stripTrailingSlash(configured);
    }
    return DEFAULT_API_BASE_URL;
}

export function apiUrl(path: string): string {
    const normalizedPath = path.startsWith("/") ? path : `/${path}`;
    return `${getApiBaseUrl()}${normalizedPath}`;
}

function stripTrailingSlash(value: string): string {
    let stripped = value;
    while (stripped.endsWith("/")) {
        stripped = stripped.slice(0, -1);
    }
    return stripped;
}

export {};
