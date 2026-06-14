import type { UserRole } from './common'

export type ConfigSource =
  | 'NONE'
  | 'LOCAL'
  | 'PROPERTIES'
  | 'ENVIRONMENT'
  | 'COMMAND_LINE'
  | 'DATABASE'

export interface OverviewVo {
  userCount: number
  holdingCount: number
  conversationCount: number
  quoteCount: number
  newsCount: number
}

export interface CollectionStatusVo {
  lastQuoteTime: string | null
  lastNewsTime: string | null
  lastMacroTime: string | null
}

export interface ConfigItemVo {
  key: string
  description: string
  type: string
  value: string | null
  source: ConfigSource
  secret: boolean
  supportedSources: ConfigSource[]
}

export interface SetConfigRequest {
  value: string
}

export interface EnabledRequest {
  enabled: boolean
}

export interface RoleRequest {
  role: UserRole
}
