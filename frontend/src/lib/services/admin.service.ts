import { apiGet, apiPut, apiDelete, apiPost } from '../api'
import type {
  OverviewVo,
  CollectionStatusVo,
  ConfigItemVo,
  UserVo,
  UserRole,
} from '../types'

export const adminApi = {
  overview: () => apiGet<OverviewVo>('/admin/overview'),
  // Backend returns a flat list (no pagination).
  users: () => apiGet<UserVo[]>('/admin/users'),
  setUserEnabled: (id: number, enabled: boolean) =>
    apiPut<UserVo>(`/admin/users/${id}/enabled`, { enabled }),
  setUserRole: (id: number, role: UserRole) =>
    apiPut<UserVo>(`/admin/users/${id}/role`, { role }),
  config: () => apiGet<ConfigItemVo[]>('/admin/config'),
  setConfig: (key: string, value: string) =>
    apiPut<void>(`/admin/config/${key}`, { value }),
  resetConfig: (key: string) => apiDelete<void>(`/admin/config/${key}`),
  collectionStatus: () => apiGet<CollectionStatusVo>('/admin/collection/status'),
  triggerCollection: () => apiPost<void>('/admin/collection/trigger'),
}
