import type {Money} from './market'

export interface ProfitLoss {
  profitLoss: Money
  percent: number
}

export type PositionPricingStatus = 'PRICED' | 'QUOTE_UNAVAILABLE' | 'FX_UNAVAILABLE'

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

export interface HoldingLot {
  instrumentId: string
  acquiredDate: string
  quantity: number
  costPrice: Money
}

export type PortfolioEventType = 'CASH_ADJUSTMENT' | 'QUANTITY_ADJUSTMENT' | 'CORRECTION'

export interface CashAdjustmentPayload {
  type: 'CASH_ADJUSTMENT'
  cash: Money
}

export interface QuantityAdjustmentPayload {
  type: 'QUANTITY_ADJUSTMENT'
  quantityDelta: number
}

export interface CorrectionPayload {
  type: 'CORRECTION'
  cash?: Money
  quantityDelta?: number
}

export type PortfolioEventPayload = CashAdjustmentPayload | QuantityAdjustmentPayload | CorrectionPayload

export interface PortfolioEventView {
  id: string
  userId: number
  instrumentId: string
  type: PortfolioEventType
  eventDate: string
  sourceInstrumentEventId?: string
  payload: PortfolioEventPayload
  createdAt: string
  updatedAt: string
}

export interface CashAdjustmentRequest {
  eventDate: string
  amount: number
  currency: string
}

export interface QuantityAdjustmentRequest {
  eventDate: string
  quantityDelta: number
}

export interface ManualCorrectionRequest {
  eventDate: string
  cashAmount?: number
  cashCurrency?: string
  quantityDelta?: number
}

export type InstrumentEventType = 'CASH_DIVIDEND' | 'SPLIT' | 'REVERSE_SPLIT' | 'CORRECTION'

export interface CashDividendPayload {
  type: 'CASH_DIVIDEND'
  cash: Money
}

export interface SplitPayload {
  type: 'SPLIT' | 'REVERSE_SPLIT'
  numerator: number
  denominator: number
}

export interface InstrumentCorrectionPayload {
  type: 'CORRECTION'
  cash?: Money
  split?: SplitPayload
}

export type InstrumentEventPayload = CashDividendPayload | SplitPayload | InstrumentCorrectionPayload

export interface InstrumentEventView {
  id: string
  source: string
  sourceEventKey: string
  instrumentId: string
  type: InstrumentEventType
  eventDate: string
  eligibilityDate: string
  effectiveDate: string
  payload: InstrumentEventPayload
  createdAt: string
  updatedAt: string
}

export interface TradeRequest {
  amount: number
  tradedAt: string
  currency: string
  manualPrice?: number
  quantity?: number
  feeDetail?: FeeDetail
  totalFee?: Money
}

export type TradeDirection = 'BUY' | 'SELL'

export type TradeStatus = 'PENDING_PRICE' | 'PENDING_FX' | 'SETTLED' | 'CANCELLED'

export type TradePriceSource = 'MANUAL' | 'INTRADAY' | 'MARKET_CLOSE' | 'NEXT_REGULAR_SESSION' | 'FUND_NAV' | 'ESTIMATED'

export type FeeType =
  | 'TOTAL'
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

export type FeeInclusion = 'EXCLUDED' | 'INCLUDED'

export interface FeeLine {
  type: FeeType
  amount: Money
}

export interface FeeDetail {
  inclusion: FeeInclusion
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
