import {apiDelete, apiGet, apiPost, apiPut} from '../api'
import type {
  GenerateInvitationCodeRequest,
  InvitationCodeUsageVo,
  InvitationCodeVo,
} from '../types'

export const invitationApi = {
  list: (createdBy?: number) =>
    apiGet<InvitationCodeVo[]>('/admin/invitation-codes', createdBy ? { createdBy } : undefined),
  generate: (body: GenerateInvitationCodeRequest) =>
    apiPost<InvitationCodeVo[]>('/admin/invitation-codes', body),
  usages: (id: number) =>
    apiGet<InvitationCodeUsageVo[]>(`/admin/invitation-codes/${id}/usages`),
  setEnabled: (id: number, enabled: boolean) =>
    apiPut<InvitationCodeVo>(`/admin/invitation-codes/${id}/enabled`, { enabled }),
  remove: (id: number) => apiDelete<void>(`/admin/invitation-codes/${id}`),
}
