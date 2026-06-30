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
  usages: (invitationCodeId: number) =>
    apiGet<InvitationCodeUsageVo[]>(
      `/admin/invitation-codes/${invitationCodeId}/usages`,
    ),
  setEnabled: (invitationCodeId: number, enabled: boolean) =>
    apiPut<InvitationCodeVo>(
      `/admin/invitation-codes/${invitationCodeId}/enabled`,
      { enabled },
    ),
  remove: (invitationCodeId: number) =>
    apiDelete<void>(`/admin/invitation-codes/${invitationCodeId}`),
}
