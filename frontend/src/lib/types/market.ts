export interface Money {
  amount: number
  currency: string
}

export interface Quote {
  instrumentId: string
  name: string
  last: Money
  changePercent: number
  timestamp: number | string
}

export interface Candle {
  date: string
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
  currency?: string
}

export interface WatchlistItem {
  instrumentId: string
  addedAt: string
}

export interface TradingDay {
  date: string
  isTradingDay: boolean
  lastTradingDay: string
}

export interface FundHolding {
  instrumentId: string
  code: string
  name: string
  weightPercent: number
  shares: number | null
  marketValue: number | null
  quarter: string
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
