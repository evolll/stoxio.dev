import {apiDelete, apiGet, apiPost, apiPut} from '../api'
import type {ChatMessageView} from '../types'
import type {
  AdminAiModelRequest, AdminAiModelVo, AdminConversationVo,
  AdminJobExecutionVo, AdminJobScheduleVo,
  CollectionStatusVo, ConfigItemVo, HoldingLotVo, OverviewVo,
  Page, UserDetailVo, UserMemoryVo, UserPreferenceVo,
  UserRole, UserStatus, UserVo, WatchlistItemVo,
  DataInstrumentVo, DataQuoteVo, DataNewsVo, DataMacroVo,
  LegalDocumentDetailVo, LegalDocumentUpdateRequest,
  AdminAiCreditPolicy, AdminAiCreditStrategyJson, AiCreditBalance, AiCreditLedgerPage,
} from '../types'

export const adminApi = {
  overview: () => apiGet<OverviewVo>('/admin/overview'),
  users: (page = 0, size = 25) => apiGet<Page<UserVo>>('/admin/users', {page, size}),
  setUserStatus: (userId: number, status: UserStatus) =>
    apiPut<UserVo>(`/admin/users/${userId}/status`, {status}),
  setUserRole: (userId: number, role: UserRole) =>
    apiPut<UserVo>(`/admin/users/${userId}/role`, {role}),
  userDetail: (userId: number) => apiGet<UserDetailVo>(`/admin/users/${userId}`),
  userHoldings: (userId: number) =>
    apiGet<HoldingLotVo[]>(`/admin/users/${userId}/holdings`),
  userWatchlist: (userId: number) =>
    apiGet<WatchlistItemVo[]>(`/admin/users/${userId}/watchlist`),
  userMemory: (userId: number) => apiGet<UserMemoryVo[]>(`/admin/users/${userId}/memory`),
  userPreferences: (userId: number) =>
    apiGet<UserPreferenceVo[]>(`/admin/users/${userId}/preferences`),
  config: () => apiGet<ConfigItemVo[]>('/admin/config'),
  setConfig: (key: string, value: string) =>
    apiPut<void>(`/admin/config/${key}`, { value }),
  resetConfig: (key: string) => apiDelete<void>(`/admin/config/${key}`),
  conversations: (page = 0, size = 25) =>
    apiGet<Page<AdminConversationVo>>('/admin/conversations', {page, size}),
  conversationMessages: (conversationId: string) =>
    apiGet<ChatMessageView[]>(`/admin/conversations/${conversationId}/messages`),
  dataInstruments: (page = 0, size = 25) =>
    apiGet<Page<DataInstrumentVo>>('/admin/data/instruments', {page, size}),
  dataQuotes: (page = 0, size = 25) =>
    apiGet<Page<DataQuoteVo>>('/admin/data/quotes', {page, size}),
  dataNews: (page = 0, size = 25) =>
    apiGet<Page<DataNewsVo>>('/admin/data/news', {page, size}),
  dataMacro: (page = 0, size = 25) =>
    apiGet<Page<DataMacroVo>>('/admin/data/macro', {page, size}),
  collectionStatus: () => apiGet<CollectionStatusVo>('/admin/collection/status'),
  triggerCollection: () => apiPost<void>('/admin/collection/trigger'),
  jobSchedules: (page = 0, size = 100) =>
    apiGet<Page<AdminJobScheduleVo>>('/admin/jobs/schedules', {page, size}),
  jobExecutions: (page = 0, size = 50) =>
    apiGet<Page<AdminJobExecutionVo>>('/admin/jobs/executions', {page, size}),
  setJobScheduleEnabled: (scheduleId: string, enabled: boolean) =>
    apiPut<AdminJobScheduleVo>(`/admin/jobs/schedules/${encodeURIComponent(scheduleId)}/enabled`, {enabled}),
  runJobScheduleInBackground: (scheduleId: string) =>
    apiPost<void>(`/admin/jobs/schedules/${encodeURIComponent(scheduleId)}/executions/background`),
  retryJobExecution: (executionId: string) =>
    apiPost<AdminJobExecutionVo>(`/admin/jobs/executions/${encodeURIComponent(executionId)}/retry`),
  models: () => apiGet<AdminAiModelVo[]>('/admin/models'),
  createModel: (body: AdminAiModelRequest) => apiPost<AdminAiModelVo>('/admin/models', body),
  getModel: (modelResourceId: string) => apiGet<AdminAiModelVo>(`/admin/models/${modelResourceId}`),
  updateModel: (modelResourceId: string, body: AdminAiModelRequest) =>
    apiPut<AdminAiModelVo>(`/admin/models/${modelResourceId}`, body),
  setModelEnabled: (modelResourceId: string, enabled: boolean) =>
    apiPut<AdminAiModelVo>(`/admin/models/${modelResourceId}/enabled`, {enabled}),
  setDefaultModel: (modelResourceId: string) =>
    apiPut<AdminAiModelVo>(`/admin/models/${modelResourceId}/default`, {}),
  reorderModels: (resourceIds: string[]) =>
    apiPut<AdminAiModelVo[]>('/admin/models/order', {resourceIds}),
  disableModel: (modelResourceId: string) =>
    apiDelete<AdminAiModelVo>(`/admin/models/${modelResourceId}`),
  legalDocuments: (language: string) => apiGet<LegalDocumentDetailVo[]>('/admin/legal-documents', {language}),
  updateLegalDocument: (documentKey: string, language: string, body: LegalDocumentUpdateRequest) =>
    apiPut<LegalDocumentDetailVo>(`/admin/legal-documents/${encodeURIComponent(documentKey)}`, body, {params: {language}}),
  creditPolicy: () => apiGet<AdminAiCreditPolicy>('/admin/credits/policy'),
  updateCreditPolicy: (body: AdminAiCreditPolicy) => apiPut<AdminAiCreditPolicy>('/admin/credits/policy', body),
  creditStrategy: () => apiGet<AdminAiCreditStrategyJson>('/admin/credits/strategy'),
  updateCreditStrategy: (json: string) =>
    apiPut<AdminAiCreditStrategyJson>('/admin/credits/strategy', {json}),
  creditUserBalance: (userId: number) => apiGet<AiCreditBalance>(`/admin/credits/users/${userId}`),
  creditUserLedger: (userId: number, cursor?: string | null, limit = 25) =>
    apiGet<AiCreditLedgerPage>(`/admin/credits/users/${userId}/ledger`, {cursor, limit}),
  grantCredit: (userId: number, amountCredits: string, reason: string) =>
    apiPost<AiCreditBalance>(`/admin/credits/users/${userId}/grants`, {amountCredits, reason}),
}
