import {apiDelete, apiGet, apiPost} from '../api'
import type {Page} from '../types'
import type {
  CashAdjustmentRequest,
  Holding,
  InstrumentEventView,
  ManualCorrectionRequest,
  PortfolioCalendarEntry,
  PortfolioEventView,
  PortfolioSummary,
  Position,
  QuantityAdjustmentRequest,
  TradeDirection,
  TradeRequest,
  TradeStatus,
  TradeView,
  WatchlistItem,
} from '../types'

export interface TradeHistoryQuery extends Record<string, unknown> {
  instrumentId?: string
  direction?: TradeDirection
  status?: TradeStatus
  startTime?: string
  endTime?: string
  page?: number
  size?: number
}

export const portfolioApi = {
  summary: () => apiGet<PortfolioSummary>('/portfolio/summary'),
  positions: () => apiGet<Position[]>('/portfolio/positions'),
  watchlist: () => apiGet<WatchlistItem[]>('/portfolio/watchlist'),
  addWatch: (instrumentId: string) => apiPost<unknown>(`/portfolio/watchlist/${encodeURIComponent(instrumentId)}`),
  removeWatch: (instrumentId: string) => apiDelete<unknown>(`/portfolio/watchlist/${encodeURIComponent(instrumentId)}`),
  holdings: () => apiGet<Holding[]>('/portfolio/holdings'),
  trade: (instrumentId: string, body: TradeRequest) =>
    apiPost<TradeView>(`/portfolio/${encodeURIComponent(instrumentId)}/trade`, body),
  trades: (query?: TradeHistoryQuery) => apiGet<Page<TradeView>>('/portfolio/trades', query),
  tradeById: (tradeId: string) => apiGet<TradeView>(`/portfolio/trades/${encodeURIComponent(tradeId)}`),
  instrumentEvents: (instrumentId: string) =>
    apiGet<InstrumentEventView[]>(`/portfolio/${encodeURIComponent(instrumentId)}/instrument-events`),
  events: (instrumentId?: string) => apiGet<PortfolioEventView[]>('/portfolio/events', { instrumentId }),
  cashAdjustment: (instrumentId: string, body: CashAdjustmentRequest) =>
    apiPost<PortfolioEventView>(`/portfolio/${encodeURIComponent(instrumentId)}/cash-adjustment`, body),
  quantityAdjustment: (instrumentId: string, body: QuantityAdjustmentRequest) =>
    apiPost<PortfolioEventView>(`/portfolio/${encodeURIComponent(instrumentId)}/quantity-adjustment`, body),
  manualCorrection: (instrumentId: string, body: ManualCorrectionRequest) =>
    apiPost<PortfolioEventView>(`/portfolio/${encodeURIComponent(instrumentId)}/manual-correction`, body),
  calendar: (period = 'day', start?: string, end?: string) =>
    apiGet<PortfolioCalendarEntry[]>('/portfolio/calendar', { period, start, end }),
}
