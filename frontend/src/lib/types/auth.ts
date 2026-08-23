import type { UserRole } from "./common";

export interface AuthResult {
    userId: number;
    username: string;
    role: UserRole;
    token: string;
}

export interface LoginRequest {
    username: string;
    password: string;
}

export interface RegisterRequest {
    username: string;
    email: string;
    password: string;
    invitationCode?: string;
    acceptedLegalDocuments?: string[];
    language?: string;
}

export interface ActivationRequest {
    token: string;
}

export interface VerificationRequest {
    email: string;
}

export interface RegisterPolicy {
    registrationEnabled: boolean;
    invitationRequired: boolean;
    emailVerificationRequired: boolean;
}
