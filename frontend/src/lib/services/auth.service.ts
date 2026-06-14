import {apiPost} from '../api'
import type {AuthResult, LoginRequest, RegisterRequest, UserVo} from '../types'

export const authApi = {
  login: (body: LoginRequest) => apiPost<AuthResult>('/user/login', body),
  register: (body: RegisterRequest) => apiPost<UserVo>('/user/register', body),
}
