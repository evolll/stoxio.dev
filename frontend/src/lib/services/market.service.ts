import {apiDelete, apiGet, apiPost} from '../api'
import type {
    BoardDailyPoint,
    BoardItem,
    BoardMember,
    BoardRankingItem,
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
  /** Restrict to one market region; omit to search all regions. */
  region?: string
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
  calendar: (instrumentId: string, limit = 120, period = 'day', start?: string, end?: string) =>
    apiGet<CalendarPoint[]>(`/market/calendar/${encodeURIComponent(instrumentId)}`, {
      limit,
      period,
      // A start+end pair pages into a historical window; omit them for the recent-N-days default.
      ...(start && end ? { start, end } : {}),
    }),
  search: (keyword: string, query: SearchQuery = {}) => {
    const params: Record<string, unknown> = { keyword, ...query }
    return apiGet<Instrument[]>('/market/instruments/search', params)
  },
  instruments: () => apiGet<WatchlistItem[]>('/market/instruments'),
  instrument: (instrumentId: string) =>
    apiGet<Instrument>(`/market/instruments/${encodeURIComponent(instrumentId)}`),
  addInstrument: (symbol: string) => apiPost<unknown>(`/market/instruments`, { symbol }),
  removeInstrument: (symbol: string) => apiDelete<unknown>(`/market/instruments/${symbol}`),
  tradingDay: (region: string, date?: string) =>
    apiGet<TradingDay>('/market/trading-day', date ? { region, date } : { region }),
  fundHoldings: (instrumentId: string) =>
    apiGet<FundHolding[]>(`/market/fund/${encodeURIComponent(instrumentId)}/holdings`),
  fundValuation: (instrumentId: string) =>
    apiGet<FundValuation>(`/market/fund/${encodeURIComponent(instrumentId)}/valuation`),
  instrumentBoards: (instrumentId: string) =>
    apiGet<BoardItem[]>(`/market/instruments/${encodeURIComponent(instrumentId)}/boards`),
  boardRanking: (limit = 10, direction: 'up' | 'down' = 'up') =>
    apiGet<BoardRankingItem[]>('/market/boards/ranking', { limit, direction }),
  boardDaily: (boardId: string, limit = 120) =>
    apiGet<BoardDailyPoint[]>(`/market/boards/${encodeURIComponent(boardId)}/daily`, { limit }),
  boardMembers: (boardId: string) =>
    apiGet<BoardMember[]>(`/market/boards/${encodeURIComponent(boardId)}/members`),
}
