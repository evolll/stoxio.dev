import {apiGet} from '../api'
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
  InstrumentCandles,
  Instrument,
  InstrumentProfile,
  InstrumentProfiles,
  InstrumentProfileType,
  Quote,
  TradingDay,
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

const instrumentInfoCache = new Map<string, Instrument>()

function rememberInstrument(instrument: Instrument): Instrument {
  instrumentInfoCache.set(instrument.id, instrument)
  return instrument
}

function rememberInstruments(instruments: Instrument[]): Instrument[] {
  instruments.forEach(rememberInstrument)
  return instruments
}

function missingInstrumentIds(instrumentIds: string[]): string[] {
  return Array.from(new Set(instrumentIds)).filter((instrumentId) => !instrumentInfoCache.has(instrumentId))
}

export const marketApi = {
  quotes: (instrumentIds: string[], currency?: string) => {
    if (instrumentIds.length === 0) {
      return Promise.resolve([])
    }
    return apiGet<Quote[]>('/instruments/quotes', {
      instrumentIds: instrumentIds.join(','),
      currency,
    })
  },
  quote: (instrumentId: string, currency?: string, date?: string) =>
    apiGet<Quote>(
      `/instruments/${encodeURIComponent(instrumentId)}/quote`,
      queryOf({currency, date}),
    ),
  candlesForInstruments: (instrumentIds: string[], query: number | CandlesQuery = 30) => {
    if (instrumentIds.length === 0) {
      return Promise.resolve([])
    }
    const params: Record<string, unknown> =
      typeof query === 'number' ? {limit: query} : {...query}
    return apiGet<InstrumentCandles[]>('/instruments/candles', {
      instrumentIds: instrumentIds.join(','),
      ...params,
    })
  },
  candles: (instrumentId: string, query: number | CandlesQuery = 30) => {
    const params: Record<string, unknown> =
      typeof query === 'number' ? { limit: query } : { ...query }
    return apiGet<Candle[]>(`/instruments/${encodeURIComponent(instrumentId)}/candles`, params)
  },
  calendar: (instrumentId: string, limit = 120, period = 'day', start?: string, end?: string) =>
    apiGet<CalendarPoint[]>(`/instruments/${encodeURIComponent(instrumentId)}/calendar`, {
      limit,
      period,
      // A start+end pair pages into a historical window; omit them for the recent-N-days default.
      ...(start && end ? { start, end } : {}),
    }),
  search: (keyword: string, query: SearchQuery = {}) => {
    const params: Record<string, unknown> = {keyword, ...query}
    return apiGet<Instrument[]>('/instruments/search', params).then(rememberInstruments)
  },
  instrument: (instrumentId: string) =>
    instrumentInfoCache.get(instrumentId)
      ? Promise.resolve(instrumentInfoCache.get(instrumentId) as Instrument)
      : apiGet<Instrument>(`/instruments/${encodeURIComponent(instrumentId)}`).then(rememberInstrument),
  instruments: async (instrumentIds: string[]) => {
    const missing = missingInstrumentIds(instrumentIds)
    if (missing.length > 0) {
      await apiGet<Instrument[]>('/instruments', {
        instrumentIds: missing.join(','),
      }).then(rememberInstruments)
    }
    return Array.from(new Set(instrumentIds))
      .map((instrumentId) => instrumentInfoCache.get(instrumentId))
      .filter((instrument): instrument is Instrument => instrument != null)
  },
  profile: (instrumentId: string, profileType: InstrumentProfileType, date?: string) =>
    apiGet<InstrumentProfile>(
      `/instruments/${encodeURIComponent(instrumentId)}/profiles/${encodeURIComponent(profileType)}`,
      date ? {date} : undefined,
    ),
  profiles: (instrumentId: string, date?: string) =>
    apiGet<InstrumentProfiles>(
      `/instruments/${encodeURIComponent(instrumentId)}/profiles`,
      date ? {date} : undefined,
    ),
  tradingDay: (region: string, date?: string) =>
    apiGet<TradingDay>('/trading-day', date ? {region, date} : {region}),
  fundHoldings: (instrumentId: string) =>
    apiGet<FundHolding[]>(`/instruments/${encodeURIComponent(instrumentId)}/holdings`),
  fundValuation: (instrumentId: string) =>
    apiGet<FundValuation>(`/instruments/${encodeURIComponent(instrumentId)}/valuation`),
  instrumentBoards: (instrumentId: string) =>
    apiGet<BoardItem[]>(`/instruments/${encodeURIComponent(instrumentId)}/boards`),
  boardRanking: (limit = 10, direction: 'up' | 'down' = 'up') =>
    apiGet<BoardRankingItem[]>('/boards/ranking', {limit, direction}),
  boardDaily: (boardId: string, limit = 120) =>
    apiGet<BoardDailyPoint[]>(`/boards/${encodeURIComponent(boardId)}/daily`, {limit}),
  boardMembers: (boardId: string) =>
    apiGet<BoardMember[]>(`/boards/${encodeURIComponent(boardId)}/members`),
}

function queryOf(params: Record<string, unknown>): Record<string, unknown> | undefined {
  const entries = Object.entries(params).filter(([, value]) => value != null && value !== '')
  return entries.length > 0 ? Object.fromEntries(entries) : undefined
}
