import {apiDelete, apiGet, apiPost} from '../api'
import type {Page} from '../types'
import type {
  Holding,
  InstrumentEventView,
  PortfolioCalendarEntry,
  PortfolioEventView,
  PortfolioSummary,
  Position,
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
  removeHoldings: (instrumentId: string) => apiDelete<unknown>(`/portfolio/${encodeURIComponent(instrumentId)}/holdings`),
  calendar: (period = 'day', start?: string, end?: string) =>
    apiGet<PortfolioCalendarEntry[]>('/portfolio/calendar', { period, start, end }),
}
