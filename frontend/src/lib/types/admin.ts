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

export type AiModelTier = 'FREE' | 'STANDARD' | 'PRO'

export interface AdminAiModelVo {
  resourceId: string
  slug: string
  displayName: string
  provider: string
  baseUrl: string
  modelName: string
  tier: AiModelTier
  contextWindow: number
  enabled: boolean
}

export interface AdminAiModelRequest {
  slug?: string | null
  displayName?: string | null
  provider?: string | null
  baseUrl?: string | null
  apiKey?: string | null
  modelName?: string | null
  tier: AiModelTier
  contextWindow?: number | null
  enabled?: boolean | null
}
