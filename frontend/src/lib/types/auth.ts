import type { UserRole } from './common'

export interface AuthResult {
  userId: number
  username: string
  role: UserRole
  token: string
}

export interface LoginRequest {
  username: string
  password: string
}

export interface RegisterRequest {
  username: string
  email: string
  password: string
}
