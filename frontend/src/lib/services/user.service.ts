import { apiGet, apiPut } from '../api'
import type {
  UserVo,
  ChangePasswordRequest,
  UpdateEmailRequest,
  UserPreferences,
} from '../types'

export const userApi = {
  me: () => apiGet<UserVo>('/me'),
  changePassword: (body: ChangePasswordRequest) => apiPut<void>('/me/password', body),
  updateEmail: (body: UpdateEmailRequest) => apiPut<UserVo>('/me/email', body),
  getPreferences: () => apiGet<UserPreferences>('/me/preferences'),
  updatePreferences: (prefs: UserPreferences) =>
    apiPut<UserPreferences>('/me/preferences', prefs),
}
