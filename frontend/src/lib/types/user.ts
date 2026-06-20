import type {UserRole, UserStatus} from './common'

export interface UserVo {
  userId: number
  username: string
  email: string
  role: UserRole
  status: UserStatus
  createdAt: string
  updatedAt: string
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}

export interface UpdateEmailRequest {
  email: string
}

export type UserPreferences = Record<string, string>
