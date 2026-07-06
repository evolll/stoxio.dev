import type {UserVo} from './user'

export interface UserDetailVo {
  user: UserVo
  counts: UserDataCountsVo
  tokenUsage: TokenUsageVo
}

export interface UserDataCountsVo {
  conversations: number
  messages: number
  holdings: number
  watchlist: number
  memory: number
  invitationUsages: number
}

export interface TokenUsageVo {
  inputTokens: number
  outputTokens: number
  totalTokens: number
  measuredTurns: number
}

export interface HoldingLotVo {
  instrumentId: string
  acquiredDate: string
  quantity: string
  costPrice: string
  currency: string
}

export interface WatchlistItemVo {
  instrumentId: string
  addedAt: string
}

export interface UserMemoryVo {
  name: string
  description: string
  content: string
  type: string
  updatedAt: string
}

export interface UserPreferenceVo {
  key: string
  value: string
}
