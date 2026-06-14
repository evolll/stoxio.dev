import { apiGet, apiPost, apiDelete } from '../api'
import type {
  WatchlistItem,
  Position,
  PortfolioSummary,
  Holding,
  TradeRequest,
  PortfolioCalendarEntry,
} from '../types'

export const portfolioApi = {
  summary: () => apiGet<PortfolioSummary>('/portfolio/summary'),
  positions: () => apiGet<Position[]>('/portfolio/positions'),
  watchlist: () => apiGet<WatchlistItem[]>('/portfolio/watchlist'),
  addWatch: (instrumentId: string) => apiPost<unknown>(`/portfolio/watchlist/${encodeURIComponent(instrumentId)}`),
  removeWatch: (instrumentId: string) => apiDelete<unknown>(`/portfolio/watchlist/${encodeURIComponent(instrumentId)}`),
  holdings: () => apiGet<Holding[]>('/portfolio/holdings'),
  trade: (instrumentId: string, body: TradeRequest) =>
    apiPost<Holding[]>(`/portfolio/${encodeURIComponent(instrumentId)}/trade`, body),
  removeHoldings: (instrumentId: string) => apiDelete<unknown>(`/portfolio/${encodeURIComponent(instrumentId)}/holdings`),
  calendar: (period = 'day', start?: string, end?: string) =>
    apiGet<PortfolioCalendarEntry[]>('/portfolio/calendar', { period, start, end }),
}
