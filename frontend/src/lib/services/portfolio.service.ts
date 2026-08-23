import { apiDelete, apiGet, apiPatch, apiPost, apiPut } from "../api";
import type { Page } from "../types";
import type {
    CashAdjustmentRequest,
    HoldingLot,
    InstrumentEventView,
    ManualCorrectionRequest,
    PortfolioCalendarEntry,
    PortfolioEventView,
    PortfolioPerformance,
    PortfolioPerformanceWindow,
    PortfolioSummary,
    Position,
    QuantityAdjustmentRequest,
    TradeDirection,
    TradeRequest,
    TradeStatus,
    TradeView,
    WatchlistItem,
    InvestmentPlan,
    InvestmentPlanExecution,
    InvestmentPlanPreview,
    InvestmentPlanRequest,
    InvestmentPlanRuleRequest,
    InvestmentPlanStatus,
} from "../types";

export interface TradeHistoryQuery extends Record<string, unknown> {
    instrumentId?: string;
    direction?: TradeDirection;
    status?: TradeStatus;
    startTime?: string;
    endTime?: string;
    page?: number;
    size?: number;
}

export const portfolioApi = {
    summary: () => apiGet<PortfolioSummary>("/user/portfolio/summary"),
    performance: (window: PortfolioPerformanceWindow, signal?: AbortSignal) =>
        apiGet<PortfolioPerformance>("/user/portfolio/performance", { window }, signal ? { signal } : undefined),
    positions: () => apiGet<Position[]>("/user/portfolio/positions"),
    position: (instrumentId: string, signal?: AbortSignal) =>
        apiGet<Position>(
            `/user/portfolio/positions/${encodeURIComponent(instrumentId)}`,
            undefined,
            signal ? { signal } : undefined,
        ),
    positionLots: (instrumentId: string, signal?: AbortSignal) =>
        apiGet<HoldingLot[]>(
            `/user/portfolio/positions/${encodeURIComponent(instrumentId)}/lots`,
            undefined,
            signal ? { signal } : undefined,
        ),
    watchlist: () => apiGet<WatchlistItem[]>("/user/portfolio/watchlist"),
    addWatch: (instrumentId: string) =>
        apiPut<unknown>(`/user/portfolio/watchlist/${encodeURIComponent(instrumentId)}`),
    removeWatch: (instrumentId: string) =>
        apiDelete<unknown>(`/user/portfolio/watchlist/${encodeURIComponent(instrumentId)}`),
    trade: (instrumentId: string, body: TradeRequest) =>
        apiPost<TradeView>(`/user/portfolio/instruments/${encodeURIComponent(instrumentId)}/trades`, body),
    trades: (query?: TradeHistoryQuery) => apiGet<Page<TradeView>>("/user/portfolio/trades", query),
    tradeById: (tradeId: string) => apiGet<TradeView>(`/user/portfolio/trades/${encodeURIComponent(tradeId)}`),
    instrumentEvents: (instrumentId: string) =>
        apiGet<InstrumentEventView[]>(`/instruments/${encodeURIComponent(instrumentId)}/events`),
    events: (instrumentId?: string) => apiGet<PortfolioEventView[]>("/user/portfolio/events", { instrumentId }),
    cashAdjustment: (instrumentId: string, body: CashAdjustmentRequest) =>
        apiPost<PortfolioEventView>(
            `/user/portfolio/instruments/${encodeURIComponent(instrumentId)}/cash-adjustments`,
            body,
        ),
    quantityAdjustment: (instrumentId: string, body: QuantityAdjustmentRequest) =>
        apiPost<PortfolioEventView>(
            `/user/portfolio/instruments/${encodeURIComponent(instrumentId)}/quantity-adjustments`,
            body,
        ),
    manualCorrection: (instrumentId: string, body: ManualCorrectionRequest) =>
        apiPost<PortfolioEventView>(
            `/user/portfolio/instruments/${encodeURIComponent(instrumentId)}/corrections`,
            body,
        ),
    calendar: (period = "day", start?: string, end?: string) =>
        apiGet<PortfolioCalendarEntry[]>("/user/portfolio/calendar", { period, start, end }),
    plans: (instrumentId?: string) => apiGet<InvestmentPlan[]>("/user/portfolio/plans", { instrumentId }),
    plan: (planId: string) => apiGet<InvestmentPlan>(`/user/portfolio/plans/${encodeURIComponent(planId)}`),
    createPlan: (body: InvestmentPlanRequest) => apiPost<InvestmentPlan>("/user/portfolio/plans", body),
    updatePlan: (planId: string, body: InvestmentPlanRuleRequest) =>
        apiPatch<InvestmentPlan>(`/user/portfolio/plans/${encodeURIComponent(planId)}`, body),
    setPlanStatus: (planId: string, status: InvestmentPlanStatus) =>
        apiPut<InvestmentPlan>(`/user/portfolio/plans/${encodeURIComponent(planId)}/status`, { status }),
    planExecutions: (planId: string, limit = 100) =>
        apiGet<InvestmentPlanExecution[]>(`/user/portfolio/plans/${encodeURIComponent(planId)}/executions`, { limit }),
    planPreview: (query: {
        instrumentId: string;
        amount: number;
        currency: string;
        frequency: InvestmentPlanRequest["frequency"];
        weekday?: number | null;
        dayOfMonth?: number | null;
        executionTime: string;
        startDate: string;
        limit?: number;
    }) => apiGet<InvestmentPlanPreview[]>("/user/portfolio/plans/previews", query),
};
