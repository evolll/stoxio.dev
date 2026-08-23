import type { UserRole, UserStatus } from "./common";

export interface UserVo {
    userId: number;
    username: string;
    email: string;
    role: UserRole;
    status: UserStatus;
    createdAt: string;
    updatedAt: string;
}

export interface ChangePasswordRequest {
    oldPassword: string;
    newPassword: string;
}

export interface UpdateEmailRequest {
    email: string;
}

export type UserPreferences = Record<string, string>;

export type InvestmentRiskLevel = "CONSERVATIVE" | "BALANCED" | "GROWTH";
export type InvestmentTimeHorizon = "SHORT" | "MEDIUM" | "LONG";
export type InvestmentInstrumentType = "STOCK" | "FUND" | "ETF" | "INDEX" | "BOND" | "FUTURES" | "CURRENCY" | "CRYPTO";
export type InvestmentRegion = "CN" | "US" | "HK" | "GLOBAL";

export interface InvestmentPreference {
    riskLevel: InvestmentRiskLevel;
    maximumDrawdown: number;
    defaultHorizon: InvestmentTimeHorizon;
    allowedInstrumentTypes: InvestmentInstrumentType[];
    allowedRegions: InvestmentRegion[];
    excludedInstrumentIds: string[];
    excludedCategories: string[];
}
