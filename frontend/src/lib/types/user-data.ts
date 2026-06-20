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
  transactions: number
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

export interface HoldingVo {
  instrumentId: string
  quantity: string
  costPrice: string
  currency: string
  buyDate: string
}

export interface TransactionVo {
  instrumentId: string
  txType: string
  quantity: string
  price: string
  currency: string
  txDate: string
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
