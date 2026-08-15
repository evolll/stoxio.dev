import {apiDelete, apiGet, apiPost, apiPut} from '../api'
import type {
  GenerateInvitationCodeRequest,
  InvitationCodeUsageVo,
  InvitationCodeVo,
  Page,
} from '../types'

export const invitationApi = {
  list: (page = 0, size = 25, createdBy?: number) =>
    apiGet<Page<InvitationCodeVo>>('/admin/invitation-codes', { page, size, createdBy }),
  generate: (body: GenerateInvitationCodeRequest) =>
    apiPost<InvitationCodeVo[]>('/admin/invitation-codes', body),
  usages: (invitationCodeId: number, page = 0, size = 25) =>
    apiGet<Page<InvitationCodeUsageVo>>(
      `/admin/invitation-codes/${invitationCodeId}/usages`,
      { page, size },
    ),
  usagesByUser: (userId: number, page = 0, size = 25) =>
    apiGet<Page<InvitationCodeUsageVo>>(
      '/admin/invitation-codes/usages',
      { userId, page, size },
    ),
  setEnabled: (invitationCodeId: number, enabled: boolean) =>
    apiPut<InvitationCodeVo>(
      `/admin/invitation-codes/${invitationCodeId}/enabled`,
      { enabled },
    ),
  remove: (invitationCodeId: number) =>
    apiDelete<void>(`/admin/invitation-codes/${invitationCodeId}`),
}
