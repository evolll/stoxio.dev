import {apiDelete, apiGet, apiPost, apiPut} from "../api";
import type {
    AdminAiCreditPolicy,
    AdminAiCreditStrategyJson,
    AdminAiModelRequest,
    AdminAiModelVo,
    AdminChannelInfoVo,
    AdminConversationVo,
    AdminCreateUserRequest,
    AdminJobExecutionVo,
    AdminJobScheduleVo,
    AdminSourceHealthVo,
    AdminUpdateUserRequest,
    AiCreditBalance,
    AiCreditLedgerPage,
    AiCreditStrategy,
    ChatMessageView,
    CollectionStatusVo,
    ConfigItemVo,
    DataInstrumentVo,
    DataMacroVo,
    DataNewsVo,
    DataQuoteVo,
    HoldingLotVo,
    LegalDocumentBundleVo,
    LegalDocumentUpdateRequest,
    OverviewVo,
    Page,
    UserDetailVo,
    UserMemoryVo,
    UserPreferenceVo,
    UserRole,
    UserStatus,
    UserVo,
    WatchlistItemVo
} from "../types";

export const adminApi = {
    overview: () => apiGet<OverviewVo>("/admin/overview"),
    users: (page = 0, size = 25, keyword?: string) => apiGet<Page<UserVo>>("/admin/users", { page, size, keyword }),
    createUser: (body: AdminCreateUserRequest) => apiPost<UserVo>("/admin/users", body),
    updateUser: (userId: number, body: AdminUpdateUserRequest) => apiPut<UserVo>(`/admin/users/${userId}`, body),
    setUserStatus: (userId: number, status: UserStatus) => apiPut<UserVo>(`/admin/users/${userId}/status`, { status }),
    setUserRole: (userId: number, role: UserRole) => apiPut<UserVo>(`/admin/users/${userId}/role`, { role }),
    userDetail: (userId: number) => apiGet<UserDetailVo>(`/admin/users/${userId}`),
    userHoldings: (userId: number) => apiGet<HoldingLotVo[]>(`/admin/users/${userId}/holdings`),
    userWatchlist: (userId: number) => apiGet<WatchlistItemVo[]>(`/admin/users/${userId}/watchlist`),
    userMemory: (userId: number) => apiGet<UserMemoryVo[]>(`/admin/users/${userId}/memory`),
    userPreferences: (userId: number) => apiGet<UserPreferenceVo[]>(`/admin/users/${userId}/preferences`),
    config: () => apiGet<ConfigItemVo[]>("/admin/config"),
    setConfig: (key: string, value: string) => apiPut<void>(`/admin/config/${key}`, { value }),
    resetConfig: (key: string) => apiDelete<void>(`/admin/config/${key}`),
    conversations: (page = 0, size = 25, userId?: number, keyword?: string) =>
        apiGet<Page<AdminConversationVo>>("/admin/conversations", { page, size, userId, keyword }),
    conversationMessages: (conversationId: string) =>
        apiGet<ChatMessageView[]>(`/admin/conversations/${conversationId}/messages`),
    dataInstruments: (page = 0, size = 25) => apiGet<Page<DataInstrumentVo>>("/admin/data/instruments", { page, size }),
    dataQuotes: (page = 0, size = 25) => apiGet<Page<DataQuoteVo>>("/admin/data/quotes", { page, size }),
    dataNews: (page = 0, size = 25) => apiGet<Page<DataNewsVo>>("/admin/data/news", { page, size }),
    dataMacro: (page = 0, size = 25) => apiGet<Page<DataMacroVo>>("/admin/data/macro", { page, size }),
    collectionStatus: () => apiGet<CollectionStatusVo>("/admin/collection/status"),
    sourceHealth: () => apiGet<AdminSourceHealthVo[]>("/admin/collection/source-health"),
    channels: () => apiGet<AdminChannelInfoVo[]>("/admin/collection/channels"),
    resetSourceHealth: (scope: string, name: string, channelId: string) =>
        apiPut<void>(
            `/admin/collection/source-health/${encodeURIComponent(scope)}/${encodeURIComponent(name)}/channels/${encodeURIComponent(channelId)}/reset`,
        ),
    unblockSourceHealth: (scope: string, name: string, channelId: string) =>
        apiPost<boolean>(
            `/admin/collection/source-health/${encodeURIComponent(scope)}/${encodeURIComponent(name)}/channels/${encodeURIComponent(channelId)}/unblock`,
        ),
    triggerCollection: () => apiPost<void>("/admin/collection/trigger"),
    jobSchedules: (page = 0, size = 100) => apiGet<Page<AdminJobScheduleVo>>("/admin/jobs/schedules", { page, size }),
    jobExecutions: (page = 0, size = 50) => apiGet<Page<AdminJobExecutionVo>>("/admin/jobs/executions", { page, size }),
    setJobScheduleEnabled: (scheduleId: string, enabled: boolean) =>
        apiPut<AdminJobScheduleVo>(`/admin/jobs/schedules/${encodeURIComponent(scheduleId)}/enabled`, { enabled }),
    runJobScheduleInBackground: (scheduleId: string) =>
        apiPost<void>(`/admin/jobs/schedules/${encodeURIComponent(scheduleId)}/executions/background`),
    retryJobExecution: (executionId: string) =>
        apiPost<AdminJobExecutionVo>(`/admin/jobs/executions/${encodeURIComponent(executionId)}/retry`),
    models: () => apiGet<AdminAiModelVo[]>("/admin/models"),
    createModel: (body: AdminAiModelRequest) => apiPost<AdminAiModelVo>("/admin/models", body),
    getModel: (modelResourceId: string) => apiGet<AdminAiModelVo>(`/admin/models/${modelResourceId}`),
    updateModel: (modelResourceId: string, body: AdminAiModelRequest) =>
        apiPut<AdminAiModelVo>(`/admin/models/${modelResourceId}`, body),
    setModelEnabled: (modelResourceId: string, enabled: boolean) =>
        apiPut<AdminAiModelVo>(`/admin/models/${modelResourceId}/enabled`, { enabled }),
    setDefaultModel: (modelResourceId: string) =>
        apiPut<AdminAiModelVo>(`/admin/models/${modelResourceId}/default`, {}),
    reorderModels: (resourceIds: string[]) => apiPut<AdminAiModelVo[]>("/admin/models/order", { resourceIds }),
    disableModel: (modelResourceId: string) => apiDelete<AdminAiModelVo>(`/admin/models/${modelResourceId}`),
    legalDocuments: () => apiGet<LegalDocumentBundleVo[]>("/admin/legal-documents"),
    updateLegalDocument: (documentKey: string, body: LegalDocumentUpdateRequest) =>
        apiPut<LegalDocumentBundleVo>(`/admin/legal-documents/${encodeURIComponent(documentKey)}`, body),
    creditPolicy: () => apiGet<AdminAiCreditPolicy>("/admin/credits/policy"),
    updateCreditPolicy: (body: AdminAiCreditPolicy) => apiPut<AdminAiCreditPolicy>("/admin/credits/policy", body),
    creditStrategy: async (): Promise<AiCreditStrategy> => {
        const response = await apiGet<AdminAiCreditStrategyJson>("/admin/credits/strategy");
        return JSON.parse(response.json) as AiCreditStrategy;
    },
    updateCreditStrategy: async (strategy: AiCreditStrategy): Promise<AiCreditStrategy> => {
        const response = await apiPut<AdminAiCreditStrategyJson>("/admin/credits/strategy", {
            json: JSON.stringify(strategy),
        });
        return JSON.parse(response.json) as AiCreditStrategy;
    },
    creditUserBalance: (userId: number) => apiGet<AiCreditBalance>(`/admin/credits/users/${userId}`),
    creditUserLedger: (userId: number, cursor?: string | null, limit = 25) =>
        apiGet<AiCreditLedgerPage>(`/admin/credits/users/${userId}/ledger`, { cursor, limit }),
    grantCredit: (userId: number, amountCredits: string, reason: string) =>
        apiPost<AiCreditBalance>(`/admin/credits/users/${userId}/grants`, { amountCredits, reason }),
};
