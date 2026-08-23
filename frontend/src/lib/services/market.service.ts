import { apiGet } from "../api";
import type {
    BoardDailyPoint,
    BoardItem,
    BoardMember,
    BoardRegion,
    BoardRankingItem,
    CalendarBucket,
    CandlePeriod,
    FundConstituent,
    FundValuation,
    Instrument,
    InstrumentCandles,
    InstrumentPerformance,
    InstrumentPerformanceWindow,
    InstrumentProfile,
    InstrumentProfiles,
    InstrumentProfileType,
    Page,
    Quote,
    TechnicalAnalysis,
    TradingDay,
} from "../types";

/** Explicit query window for candle reads. */
export interface CandlesQuery {
    /** Aggregation period; omit for the default daily series. */
    period?: CandlePeriod;
    /** Inclusive range start (YYYY-MM-DD). */
    start: string;
    /** Inclusive range end (YYYY-MM-DD). */
    end: string;
}

/** Optional paging/filter query for {@link marketApi.search}. */
export interface SearchQuery {
    /** Restrict to one instrument type; omit to search all types. */
    type?: string;
    /** Restrict to one market region; omit to search all regions. */
    region?: string;
    /** Number of leading results to skip; advance by `limit` to page. */
    offset?: number;
    /** Page size. */
    limit?: number;
}

const MAX_INSTRUMENT_CACHE_ENTRIES = 512;
const instrumentInfoCache = new Map<string, Instrument>();

function rememberInstrument(instrument: Instrument): Instrument {
    instrumentInfoCache.delete(instrument.id);
    instrumentInfoCache.set(instrument.id, instrument);
    while (instrumentInfoCache.size > MAX_INSTRUMENT_CACHE_ENTRIES) {
        const oldestId = instrumentInfoCache.keys().next().value;
        if (oldestId === undefined) {
            break;
        }
        instrumentInfoCache.delete(oldestId);
    }
    return instrument;
}

function rememberInstruments(instruments: Instrument[]): Instrument[] {
    instruments.forEach(rememberInstrument);
    return instruments;
}

function missingInstrumentIds(instrumentIds: string[]): string[] {
    return Array.from(new Set(instrumentIds)).filter((instrumentId) => !instrumentInfoCache.has(instrumentId));
}

export const marketApi = {
    quotes: (instrumentIds: string[], currency?: string) => {
        if (instrumentIds.length === 0) {
            return Promise.resolve([]);
        }
        return apiGet<Quote[]>("/instruments/quotes", {
            instrumentIds: instrumentIds.join(","),
            currency,
        });
    },
    quote: (instrumentId: string, currency?: string, date?: string, signal?: AbortSignal) =>
        apiGet<Quote>(
            `/instruments/${encodeURIComponent(instrumentId)}/quote`,
            queryOf({ currency, date }),
            signal ? { signal } : undefined,
        ),
    candlesForInstruments: (instrumentIds: string[], query: CandlesQuery) => {
        if (instrumentIds.length === 0) {
            return Promise.resolve([]);
        }
        return apiGet<InstrumentCandles[]>("/instruments/candles", {
            instrumentIds: instrumentIds.join(","),
            ...query,
        });
    },
    candles: (instrumentId: string, query: CandlesQuery, signal?: AbortSignal) =>
        apiGet<InstrumentCandles[]>(
            "/instruments/candles",
            {
                instrumentIds: instrumentId,
                ...query,
            },
            signal ? { signal } : undefined,
        ).then((results) => results[0]?.candles ?? []),
    calendar: (instrumentId: string, period: string, query: { start: string; end: string }) =>
        apiGet<CalendarBucket[]>(`/instruments/${encodeURIComponent(instrumentId)}/calendar`, {
            period,
            ...query,
        }),
    technicalAnalysis: (instrumentId: string, currency?: string) =>
        apiGet<TechnicalAnalysis>(
            `/instruments/${encodeURIComponent(instrumentId)}/technical-indicators`,
            queryOf({ currency }),
        ),
    instrumentPerformance: (instrumentId: string, window: InstrumentPerformanceWindow, signal?: AbortSignal) =>
        apiGet<InstrumentPerformance>(
            `/instruments/${encodeURIComponent(instrumentId)}/performance`,
            { window },
            signal ? { signal } : undefined,
        ),
    search: (keyword: string, query: SearchQuery = {}) => {
        const params: Record<string, unknown> = { keyword, ...query };
        return apiGet<Instrument[]>("/instruments/search", params).then(rememberInstruments);
    },
    instrument: (instrumentId: string, signal?: AbortSignal) => {
        const cached = instrumentInfoCache.get(instrumentId);
        return cached
            ? Promise.resolve(cached)
            : apiGet<Instrument>(
                  `/instruments/${encodeURIComponent(instrumentId)}`,
                  undefined,
                  signal ? { signal } : undefined,
              ).then(rememberInstrument);
    },
    instruments: async (instrumentIds: string[]) => {
        const missing = missingInstrumentIds(instrumentIds);
        if (missing.length > 0) {
            await apiGet<Instrument[]>("/instruments", {
                instrumentIds: missing.join(","),
            }).then(rememberInstruments);
        }
        return Array.from(new Set(instrumentIds))
            .map((instrumentId) => instrumentInfoCache.get(instrumentId))
            .filter((instrument): instrument is Instrument => instrument != null);
    },
    profile: (instrumentId: string, profileType: InstrumentProfileType, date?: string) =>
        apiGet<InstrumentProfile>(
            `/instruments/${encodeURIComponent(instrumentId)}/profiles/${encodeURIComponent(profileType)}`,
            date ? { date } : undefined,
        ),
    profiles: (instrumentId: string, date?: string) =>
        apiGet<InstrumentProfiles>(
            `/instruments/${encodeURIComponent(instrumentId)}/profiles`,
            date ? { date } : undefined,
        ),
    tradingDay: (region: string, date?: string, signal?: AbortSignal) =>
        apiGet<TradingDay>("/trading-day", date ? { region, date } : { region }, signal ? { signal } : undefined),
    fundConstituents: (instrumentId: string) =>
        apiGet<FundConstituent[]>(`/instruments/${encodeURIComponent(instrumentId)}/constituents`),
    fundValuation: (instrumentId: string) =>
        apiGet<FundValuation>(`/instruments/${encodeURIComponent(instrumentId)}/valuation`),
    instrumentBoards: (instrumentId: string) =>
        apiGet<BoardItem[]>(`/instruments/${encodeURIComponent(instrumentId)}/boards`),
    boards: (region: BoardRegion = "CN") => apiGet<BoardItem[]>("/boards", { region }),
    boardRanking: (region: BoardRegion, limit = 10, direction: "up" | "down" = "up") =>
        apiGet<BoardRankingItem[]>("/boards/ranking", { region, limit, direction }),
    boardDaily: (boardId: string, limit = 120) =>
        apiGet<BoardDailyPoint[]>(`/boards/${encodeURIComponent(boardId)}/daily`, { limit }),
    boardMembers: (boardId: string, region: BoardRegion, page = 0, size = 30) =>
        apiGet<Page<BoardMember>>(`/boards/${encodeURIComponent(boardId)}/members`, { region, page, size }),
};

function queryOf(params: Record<string, unknown>): Record<string, unknown> | undefined {
    const entries = Object.entries(params).filter(([, value]) => value != null && value !== "");
    return entries.length > 0 ? Object.fromEntries(entries) : undefined;
}
