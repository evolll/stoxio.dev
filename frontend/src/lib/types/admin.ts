import type {UserRole, UserStatus} from "./common";

export type ConfigSource = "NONE" | "LOCAL" | "PROPERTIES" | "ENVIRONMENT" | "COMMAND_LINE" | "DATABASE";

export interface OverviewVo {
    userCount: number;
    holdingCount: number;
    conversationCount: number;
    quoteCount: number;
    newsCount: number;
}

export interface CollectionStatusVo {
    lastQuoteTime: string | null;
    lastNewsTime: string | null;
    lastMacroTime: string | null;
}

export interface AdminSourceHealthVo {
    scope: string;
    name: string;
    channelId: string | null;
    state: "ACTIVE" | "SUSPENDED" | "PROBING" | "DISABLED";
    consecutiveFailures: number;
    lastFailureKind: string | null;
    suspendedUntil: string | null;
}

export interface AdminChannelInfoVo {
    id: string;
    direct: boolean;
    scheme: string | null;
    host: string | null;
    port: number | null;
    hasCredentials: boolean;
}

export interface ConfigItemVo {
    key: string;
    description: string;
    type: string;
    value: string | null;
    source: ConfigSource;
    secret: boolean;
    supportedSources: ConfigSource[];
}

export interface SetConfigRequest {
    value: string;
}

export interface EnabledRequest {
    enabled: boolean;
}

export interface RoleRequest {
    role: UserRole;
}

export interface AdminCreateUserRequest {
    username: string;
    email: string;
    password: string;
    role: UserRole;
}

export interface AdminUpdateUserRequest {
    username?: string;
    email?: string;
    password?: string;
    role?: UserRole;
    status?: UserStatus;
}

export interface InvitationCodeMetadataVo {
    note?: string | null;
    batch?: string | null;
}

export interface InvitationCodeVo {
    id: number;
    code: string;
    maxUses: number;
    usedCount: number;
    expiresAt: string;
    createdBy: number;
    enabled: boolean;
    metadata: InvitationCodeMetadataVo | null;
    createdAt: string;
    updatedAt: string;
}

export interface InvitationCodeUsageVo {
    id: number;
    invitationCodeId: number;
    code: string;
    userId: number;
    username: string | null;
    email: string | null;
    registeredAt: string;
}

export interface AdminConversationVo {
    id: string;
    userId: number;
    title: string;
    createdAt: string;
    updatedAt: string;
    pinned: boolean;
}

export interface GenerateInvitationCodeRequest {
    count: number;
    maxUses?: number;
    expiresAt?: string | null;
    note?: string | null;
}

export interface AdminAiModelMockConnection {
    provider: "mock";
    modelName: string;
    inputTokens: number;
    outputTokens: number;
    responseText?: string | null;
    responseDelayMillis: number;
}

export interface AdminAiModelOpenAiConnection {
    provider: string;
    baseUrl: string;
    modelName: string;
}

export type AdminAiModelConnection = AdminAiModelOpenAiConnection | AdminAiModelMockConnection;

export interface AdminAiModelExecution {
    contextWindow: number;
    maximumOutputTokens: number;
    reasoningEffort?: string | null;
}

export interface AdminAiModelPricing {
    inputCreditsPer1k: string;
    outputCreditsPer1k: string;
}

export interface AdminAiModelVo {
    resourceId: string;
    order: number;
    isDefault: boolean;
    enabled: boolean;
    labels: Record<string, string>;
    connection: AdminAiModelConnection;
    execution: AdminAiModelExecution;
    pricing: AdminAiModelPricing;
}

export interface AdminAiModelRequest {
    labels: Record<string, string>;
    connection: AdminAiModelConnection & { apiKey?: string | null };
    execution: AdminAiModelExecution;
    pricing: AdminAiModelPricing;
    enabled: boolean;
}

export type AdminJobScheduleStatus = "PENDING" | "RUNNING" | "DONE" | "FAILED";
export type AdminJobExecutionStatus = "PENDING" | "RUNNING" | "RETRYING" | "SUCCEEDED" | "FAILED" | "SKIPPED";
export type AdminJobTriggerType = "ONCE" | "CRON" | "INTERVAL" | "EVENT";

export interface AdminJobTrigger {
    type: AdminJobTriggerType;
    fireAt?: string | null;
    cron?: string | null;
    zone?: string | null;
    intervalSeconds?: number | null;
    eventType?: string | null;
    eventKey?: string | null;
}

export interface AdminJobScheduleVo {
    id: string;
    definitionKey: string;
    jobKey: string;
    enabled: boolean;
    status: AdminJobScheduleStatus;
    trigger: AdminJobTrigger;
    parameters: { values: Record<string, unknown> };
    metadata: {
        title?: string | null;
        description?: string | null;
        attributes: Record<string, unknown>;
    };
    nextFireAt: string | null;
    lastFiredAt: string | null;
    runCount: number;
    createdAt: string;
    updatedAt: string;
}

export interface AdminJobError {
    code: string;
    message: string;
    details: Record<string, unknown>;
}

export interface AdminJobResult {
    summary?: string | null;
    metrics: Record<string, unknown>;
    output: Record<string, unknown>;
    error?: AdminJobError | null;
}

export interface AdminJobExecutionVo {
    id: string;
    scheduleId: string;
    jobKey: string;
    triggerSource: string;
    status: AdminJobExecutionStatus;
    plannedFireAt: string | null;
    startedAt: string | null;
    endedAt: string | null;
    attempt: number;
    result: AdminJobResult | null;
    createdAt: string;
    updatedAt: string;
}
