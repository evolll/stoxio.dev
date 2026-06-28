import type {Money} from './market'

export interface ProfitLoss {
  profitLoss: Money
  percent: number
}

export type PositionPricingStatus = 'PRICED' | 'QUOTE_UNAVAILABLE'

export interface Position {
  instrumentId: string
  name: string
  quantity: number
  costPrice: Money
  lastPrice: Money
  marketValue: Money
  today: ProfitLoss
  total: ProfitLoss
  pricingStatus: PositionPricingStatus
}

export interface PortfolioSummary {
  totalValue: Money
  today: ProfitLoss
  total: ProfitLoss
}

export interface Holding {
  instrumentId: string
  quantity: number
  costPrice: Money
}

export interface TradeRequest {
  amount: number
  tradedAt: string
  currency: string
  manualPrice?: number
  quantity?: number
  feeDetail?: FeeDetail
}

export type TradeDirection = 'BUY' | 'SELL'

export type TradeStatus = 'PENDING_PRICE' | 'PENDING_FX' | 'SETTLED' | 'CANCELLED'

export type TradePriceSource = 'MANUAL' | 'INTRADAY' | 'MARKET_CLOSE' | 'NEXT_REGULAR_SESSION' | 'FUND_NAV' | 'ESTIMATED'

export type FeeType =
  | 'COMMISSION'
  | 'STAMP_DUTY'
  | 'TRANSFER_FEE'
  | 'PLATFORM_FEE'
  | 'SUBSCRIPTION_FEE'
  | 'REDEMPTION_FEE'
  | 'MANAGEMENT_FEE'
  | 'CUSTODY_FEE'
  | 'SALES_SERVICE_FEE'
  | 'TAX'
  | 'OTHER'

export interface FeeLine {
  type: FeeType
  amount: Money
}

export interface FeeDetail {
  lines: FeeLine[]
}

export interface TradeView {
  id: string
  instrumentId: string
  direction: TradeDirection
  status: TradeStatus
  amount: Money
  quantity?: number
  price?: Money
  priceSource?: TradePriceSource
  feeDetail?: FeeDetail
  tradedAt: string
  createdAt: string
  updatedAt: string
}

export interface PortfolioCalendarEntry {
  date: string
  profitLoss: number
  percent: number
  currency: string
}
