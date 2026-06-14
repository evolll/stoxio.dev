import type { UserRole } from './common'

export interface UserVo {
  userId: number
  username: string
  email: string
  role: UserRole
  enabled: boolean
  locked: boolean
  canceled: boolean
  createTime: string
  updateTime: string
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}

export interface UpdateEmailRequest {
  email: string
}

export type UserPreferences = Record<string, string>
