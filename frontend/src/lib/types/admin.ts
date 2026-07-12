import type {UserRole} from './common'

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

export interface InvitationCodeMetadataVo {
  note?: string | null
  batch?: string | null
}

export interface InvitationCodeVo {
  id: number
  code: string
  maxUses: number
  usedCount: number
  expiresAt: string
  createdBy: number
  enabled: boolean
  metadata: InvitationCodeMetadataVo | null
  createdAt: string
  updatedAt: string
}

export interface InvitationCodeUsageVo {
  id: number
  invitationCodeId: number
  code: string
  userId: number
  username: string | null
  email: string | null
  registeredAt: string
}

export interface AdminConversationVo {
  id: string
  userId: number
  title: string
  createdAt: string
  updatedAt: string
  pinned: boolean
}

export interface GenerateInvitationCodeRequest {
  count: number
  maxUses?: number
  expiresAt?: string | null
  note?: string | null
}

export interface AdminAiModelConnection {
  provider: string
  baseUrl: string
  modelName: string
}

export interface AdminAiModelExecution {
  contextWindow: number
  reasoningEffort?: string | null
}

export interface AdminAiModelPricing {
  inputCreditCostPer1k: number
  outputCreditCostPer1k: number
}

export interface AdminAiModelVo {
  resourceId: string
  order: number
  isDefault: boolean
  enabled: boolean
  labels: Record<string, string>
  connection: AdminAiModelConnection
  execution: AdminAiModelExecution
  pricing: AdminAiModelPricing
}

export interface AdminAiModelRequest {
  labels: Record<string, string>
  connection: AdminAiModelConnection & { apiKey?: string | null }
  execution: AdminAiModelExecution
  pricing: AdminAiModelPricing
  enabled: boolean
}
