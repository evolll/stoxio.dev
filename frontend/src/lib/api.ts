import axios, {type AxiosInstance, type AxiosResponse, type InternalAxiosRequestConfig,} from 'axios'
import type {ApiEnvelope} from './types'
import i18n from '@/i18n'

// Unified backend success code.
const SUCCESS_CODE = '00000'
const TOKEN_KEY = 'stoxio_token'

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setStoredToken(token: string | null) {
  if (token) {
      localStorage.setItem(TOKEN_KEY, token)
  }
  else localStorage.removeItem(TOKEN_KEY)
}

// Error thrown when the envelope status is not the success code.
export class ApiError extends Error {
  code: string
  constructor(code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}

const api: AxiosInstance = axios.create({
  baseURL: '/api/v1',
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})

// Inject the bearer token from storage (kept in sync by the auth store).
api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getStoredToken()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  // Forward the active locale so the backend can localize responses/errors.
  config.headers.set('Accept-Language', i18n.global.locale.value)
  return config
})

// Unwrap the unified envelope { code, message, data }: return data on success, throw otherwise.
api.interceptors.response.use(
  (response: AxiosResponse<ApiEnvelope<unknown>>) => {
    const body = response.data
    // Some endpoints (e.g. health) may not be enveloped; pass through.
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === SUCCESS_CODE) {
        // Replace payload with unwrapped data for callers.
        response.data = body.data as never
        return response
      }
      throw new ApiError(body.code, body.message || 'Request failed')
    }
    return response
  },
  (error) => {
    // Surface a clean message for transport-level errors.
    const message =
      error?.response?.data?.message ||
      error?.message ||
      'Network error'
    return Promise.reject(new ApiError(error?.response?.status?.toString() ?? 'ERR', message))
  },
)

// Typed helpers returning the unwrapped data directly.
export async function apiGet<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const res = await api.get<T>(url, { params })
  return res.data
}

export async function apiPost<T>(url: string, data?: unknown): Promise<T> {
  const res = await api.post<T>(url, data)
  return res.data
}

export async function apiPut<T>(url: string, data?: unknown): Promise<T> {
  const res = await api.put<T>(url, data)
  return res.data
}

export async function apiDelete<T>(url: string): Promise<T> {
  const res = await api.delete<T>(url)
  return res.data
}

export default api
