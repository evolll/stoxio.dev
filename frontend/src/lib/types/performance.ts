export type PerformanceMetricStatus =
    | "AVAILABLE"
    | "INSUFFICIENT_DATA"
    | "ZERO_VARIANCE"
    | "MISSING_BENCHMARK"
    | "MISSING_RISK_FREE_RATE"
    | "INVALID_INPUT"
    | "NOT_APPLICABLE";

export interface PerformanceMetric {
    value: number | null;
    status: PerformanceMetricStatus;
}

export interface DrawdownSnapshot {
    maximumDrawdown: PerformanceMetric;
    peakDate: string | null;
    troughDate: string | null;
    recoveryDate: string | null;
    durationObservations: number | null;
}

export interface PerformanceSnapshot {
    observationCount: number;
    startDate: string | null;
    endDate: string | null;
    annualizationFactor: number;
    riskFreeRateStatus: "PROVIDED" | "ASSUMED_ZERO" | "UNAVAILABLE";
    totalReturn: PerformanceMetric;
    annualizedReturn: PerformanceMetric;
    volatility: PerformanceMetric;
    sharpeRatio: PerformanceMetric;
    sortinoRatio: PerformanceMetric;
    drawdown: DrawdownSnapshot;
    calmarRatio: PerformanceMetric;
    alpha: PerformanceMetric;
    beta: PerformanceMetric;
    informationRatio: PerformanceMetric;
    valueAtRisk95: PerformanceMetric;
    conditionalValueAtRisk95: PerformanceMetric;
}

export type InstrumentPerformanceWindow = "THREE_MONTHS" | "ONE_YEAR" | "THREE_YEARS";

export type TotalReturnSeriesStatus =
    "AVAILABLE" | "INSUFFICIENT_DATA" | "INVALID_PRICE" | "CURRENCY_MISMATCH" | "SOURCE_UNAVAILABLE";

export interface InstrumentPerformance {
    instrumentId: string;
    window: InstrumentPerformanceWindow;
    dataDate: string;
    adjustmentBasis: "FORWARD_ADJUSTED" | "RAW" | "UNIT_NAV" | "TOTAL_RETURN";
    seriesStatus: TotalReturnSeriesStatus;
    performance: PerformanceSnapshot;
}
