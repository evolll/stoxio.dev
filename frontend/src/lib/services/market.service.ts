import {apiDelete, apiGet, apiPost} from '../api'
import type {
    BoardItem,
    CalendarPoint,
    Candle,
    CandlePeriod,
    FundHolding,
    FundValuation,
    Instrument,
    Quote,
    TradingDay,
    WatchlistItem
} from '../types'

/** Optional query for {@link marketApi.candles}. */
export interface CandlesQuery {
  /** Aggregation period; omit for the default daily series. */
  period?: CandlePeriod
  /** Inclusive range start (YYYY-MM-DD). Requires `end` to take effect server-side. */
  start?: string
  /** Inclusive range end (YYYY-MM-DD). */
  end?: string
  /** Fallback count of most-recent candles when no range is given. */
  limit?: number
}

/** Optional paging/filter query for {@link marketApi.search}. */
export interface SearchQuery {
  /** Restrict to one instrument type; omit to search all types. */
  type?: string
  /** Number of leading results to skip; advance by `limit` to page. */
  offset?: number
  /** Page size. */
  limit?: number
}

export const marketApi = {
  quote: (instrumentId: string, currency?: string) =>
    apiGet<Quote>(`/market/quote/${encodeURIComponent(instrumentId)}`, currency ? { currency } : undefined),
  candles: (instrumentId: string, query: number | CandlesQuery = 30) => {
    const params: Record<string, unknown> =
      typeof query === 'number' ? { limit: query } : { ...query }
    return apiGet<Candle[]>(`/market/candles/${encodeURIComponent(instrumentId)}`, params)
  },
  calendar: (instrumentId: string, limit = 120, period = 'day') =>
    apiGet<CalendarPoint[]>(`/market/calendar/${encodeURIComponent(instrumentId)}`, { limit, period }),
  search: (keyword: string, query: SearchQuery = {}) => {
    const params: Record<string, unknown> = { keyword, ...query }
    return apiGet<Instrument[]>('/market/instruments/search', params)
  },
  instruments: () => apiGet<WatchlistItem[]>('/market/instruments'),
  addInstrument: (symbol: string) => apiPost<unknown>(`/market/instruments`, { symbol }),
  removeInstrument: (symbol: string) => apiDelete<unknown>(`/market/instruments/${symbol}`),
  tradingDay: (type: string, date?: string) =>
    apiGet<TradingDay>('/market/trading-day', date ? { type, date } : { type }),
  fundHoldings: (code: string) =>
    apiGet<FundHolding[]>(`/market/fund/${encodeURIComponent(code)}/holdings`),
  fundValuation: (code: string) =>
    apiGet<FundValuation>(`/market/fund/${encodeURIComponent(code)}/valuation`),
  instrumentBoards: (instrumentId: string) =>
    apiGet<BoardItem[]>(`/market/instruments/${encodeURIComponent(instrumentId)}/boards`),
}
