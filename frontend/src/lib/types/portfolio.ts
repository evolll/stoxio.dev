import type { Money } from './market'

export interface ProfitLoss {
  profitLoss: Money
  percent: number
}

export interface Position {
  instrumentId: string
  name: string
  quantity: number
  costPrice: Money
  lastPrice: Money
  marketValue: Money
  today: ProfitLoss
  total: ProfitLoss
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
  buyTime?: string
  currency?: string
  manualPrice?: number
}

export interface PortfolioCalendarEntry {
  date: string
  profitLoss: number
  percent: number
  currency: string
}
