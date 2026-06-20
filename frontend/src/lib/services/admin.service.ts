import {apiDelete, apiGet, apiPost, apiPut} from '../api'
import type {ChatMessageView} from '../types'
import type {
  AdminAiModelRequest, AdminAiModelVo, AdminConversationVo,
  CollectionStatusVo, ConfigItemVo, HoldingVo, OverviewVo,
  Page, TransactionVo, UserDetailVo, UserMemoryVo, UserPreferenceVo,
  UserRole, UserStatus, UserVo, WatchlistItemVo,
  DataInstrumentVo, DataQuoteVo, DataNewsVo, DataMacroVo,
} from '../types'

export const adminApi = {
  overview: () => apiGet<OverviewVo>('/admin/overview'),
  // Backend returns a flat list (no pagination).
  users: () => apiGet<UserVo[]>('/admin/users'),
  setUserStatus: (id: number, status: UserStatus) =>
    apiPut<UserVo>(`/admin/users/${id}/status`, { status }),
  setUserRole: (id: number, role: UserRole) =>
    apiPut<UserVo>(`/admin/users/${id}/role`, { role }),
  userDetail: (id: number) => apiGet<UserDetailVo>(`/admin/users/${id}`),
  userHoldings: (id: number) => apiGet<HoldingVo[]>(`/admin/users/${id}/holdings`),
  userTransactions: (id: number) => apiGet<TransactionVo[]>(`/admin/users/${id}/transactions`),
  userWatchlist: (id: number) => apiGet<WatchlistItemVo[]>(`/admin/users/${id}/watchlist`),
  userMemory: (id: number) => apiGet<UserMemoryVo[]>(`/admin/users/${id}/memory`),
  userPreferences: (id: number) => apiGet<UserPreferenceVo[]>(`/admin/users/${id}/preferences`),
  config: () => apiGet<ConfigItemVo[]>('/admin/config'),
  setConfig: (key: string, value: string) =>
    apiPut<void>(`/admin/config/${key}`, { value }),
  resetConfig: (key: string) => apiDelete<void>(`/admin/config/${key}`),
  conversations: (page = 0, size = 25) =>
    apiGet<Page<AdminConversationVo>>('/admin/conversations', { page, size }),
  conversationMessages: (id: string) =>
    apiGet<ChatMessageView[]>(`/admin/conversations/${id}/messages`),
  dataInstruments: (page = 0, size = 25) =>
    apiGet<Page<DataInstrumentVo>>('/admin/data/instruments', { page, size }),
  dataQuotes: (page = 0, size = 25) =>
    apiGet<Page<DataQuoteVo>>('/admin/data/quotes', { page, size }),
  dataNews: (page = 0, size = 25) =>
    apiGet<Page<DataNewsVo>>('/admin/data/news', { page, size }),
  dataMacro: (page = 0, size = 25) =>
    apiGet<Page<DataMacroVo>>('/admin/data/macro', { page, size }),
  collectionStatus: () => apiGet<CollectionStatusVo>('/admin/collection/status'),
  triggerCollection: () => apiPost<void>('/admin/collection/trigger'),
  models: () => apiGet<AdminAiModelVo[]>('/admin/models'),
  getModel: (tier: string) => apiGet<AdminAiModelVo>(`/admin/models/${tier}`),
  updateModel: (tier: string, body: AdminAiModelRequest) =>
    apiPut<AdminAiModelVo>(`/admin/models/${tier}`, body),
}
