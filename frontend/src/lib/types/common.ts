// Shared API types matching the backend contract (/api/v1).
// Backend returns { code, message, data } directly (not nested under "status").

export interface ApiEnvelope<T> {
    code: string;
    message: string;
    data: T;
}

export interface Page<T> {
    content: T[];
    page: number;
    size: number;
    total: number;
    totalPages?: number;
}

export type UserRole = "USER" | "ADMIN";

export type UserStatus = "ACTIVE" | "DISABLED" | "LOCKED" | "CANCELED";
