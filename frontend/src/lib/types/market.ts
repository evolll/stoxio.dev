export interface Money {
  amount: number
  currency: string
}

export interface Quote {
  instrumentId: string
  last: Money
  changePercent: number
  timestamp: number | string
}

export interface Candle {
  date: string
  barAt: string
  period: CandlePeriod
  open: number
  high: number
  low: number
  close: number
  volume: number
  currency: string
}

export type CandlePeriod =
  | 'MIN_1'
  | 'MIN_5'
  | 'MIN_15'
  | 'MIN_30'
  | 'MIN_60'
  | 'DAILY'
  | 'WEEKLY'
  | 'MONTHLY'

export interface CalendarPoint {
  date: string
  close: number
  changePercent: number
  currency: string
}

export interface Instrument {
  id: string
  code: string
  name: string
  type: string
  region: string
  currency: string
}

export interface WatchlistItem {
  instrumentId: string
  name: string | null
  type: string | null
  addedAt: string
}

export interface TradingDay {
  date: string
  isTradingDay: boolean
  lastTradingDay: string
}

export type DisclosureLevel = 'QUARTERLY' | 'INTERIM_ANNUAL'

export interface FundHolding {
  instrumentId: string
  code: string
  name: string | null
  weightPercent: number
  shares: number | null
  marketValue: number | null
  reportDate: string
  level: DisclosureLevel
  lastPrice: Money | null
  changePercent: number | null
}

export interface FundValuation {
  navDate: string | null
  officialNav: Money
  officialEstimate: Money | null
  officialEstimatePercent: number | null
  selfEstimate: Money | null
  selfEstimatePercent: number | null
  constituentCoverage: number
}

export interface BoardItem {
  id: string
  type: string
  name: string
}

export interface BoardRankingItem {
  id: string
  type: string
  name: string
  closeValue: Money
  changePercent: number
  date: string
}

export interface BoardDailyPoint {
  date: string
  closeValue: Money
  changePercent: number
}

export interface BoardMember {
  instrumentId: string
  code: string
  name: string | null
  last: Money | null
  changePercent: number | null
}
