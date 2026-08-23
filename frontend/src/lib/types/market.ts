export interface Money {
    amount: number;
    currency: string;
}

export interface Quote {
    instrumentId: string;
    last: Money;
    changePercent: number;
    timestamp: number | string;
}

export interface Candle {
    date: string;
    barAt: string;
    period: CandlePeriod;
    open: number;
    high: number;
    low: number;
    close: number;
    volume: number;
    currency: string;
}

export interface InstrumentCandles {
    instrumentId: string;
    candles: Candle[];
}

export type CandlePeriod = "MIN_1" | "MIN_5" | "MIN_15" | "MIN_30" | "MIN_60" | "DAILY" | "WEEKLY" | "MONTHLY";

export interface CalendarBucket {
    date: string;
    period: "DAY" | "WEEK" | "MONTH" | "YEAR";
    startDate: string;
    endDate: string;
    close: number;
    changePercent: number;
    tradingDays: number;
    currency: string;
}

export type TechnicalAnalysisStatus = "AVAILABLE" | "INSUFFICIENT_HISTORY" | "UNAVAILABLE" | "UNSUPPORTED";

export interface TechnicalMacd {
    line: Money;
    signal: Money;
    histogram: Money;
}

export interface TechnicalKdj {
    k: number;
    d: number;
    j: number;
}

export interface TechnicalBollingerBands {
    upper: Money;
    middle: Money;
    lower: Money;
}

export interface TechnicalAnalysis {
    instrumentId: string;
    asOf: string | null;
    adjustmentBasis: "FORWARD_ADJUSTED" | "UNIT_NAV" | "RAW";
    status: TechnicalAnalysisStatus;
    availableCandles: number;
    warning: string | null;
    movingAverages: Record<string, Money>;
    exponentialMovingAverages: Record<string, Money>;
    macd: TechnicalMacd | null;
    rsi: Record<string, number>;
    kdj: TechnicalKdj | null;
    bollingerBands: TechnicalBollingerBands | null;
}

export interface Instrument {
    id: string;
    code: string;
    name: string;
    type: string;
    region: string;
    currency: string;
}

export interface WatchlistItem {
    instrumentId: string;
    name: string | null;
    type: string | null;
    addedAt: string;
}

export interface TradingDay {
    date: string;
    isTradingDay: boolean;
    lastTradingDay: string;
}

export type CompositionCompleteness = "PARTIAL" | "FULL";

export interface FundConstituent {
    instrumentId: string;
    code: string;
    name: string | null;
    weightPercent: number;
    shares: number | null;
    marketValue: number | null;
    reportDate: string;
    completeness: CompositionCompleteness;
    lastPrice: Money | null;
    changePercent: number | null;
}

export interface FundValuation {
    navDate: string | null;
    publishedNav: Money;
    upstreamEstimate: Money | null;
    upstreamEstimatePercent: number | null;
    selfEstimate: Money | null;
    selfEstimatePercent: number | null;
    constituentCoverage: number;
}

export interface BoardItem {
    id: string;
    type: string;
    name: string;
    parentId: string | null;
    region: BoardRegion;
    taxonomyCode: string;
}

export type BoardRegion = "CN" | "US" | "HK" | "GLOBAL";

export interface BoardRankingItem {
    id: string;
    type: string;
    name: string;
    region: BoardRegion;
    closeValue: Money;
    changePercent: number;
    date: string;
    quality: string;
    coverage: number | null;
}

export interface BoardDailyPoint {
    date: string;
    closeValue: Money;
    changePercent: number;
    quality: string;
    coverage: number | null;
}

export interface BoardMember {
    instrumentId: string;
    code: string;
    name: string | null;
    last: Money | null;
    changePercent: number | null;
}

export type InstrumentProfileType = "TRADE_CONSTRAINTS" | "FEE_SCHEDULE" | "CONTRACT_SPEC";

export interface InstrumentProfile {
    instrumentId: string;
    profileType: InstrumentProfileType;
    effectiveDate: string;
    payload: InstrumentProfilePayload;
}

export interface InstrumentProfiles {
    instrumentId: string;
    date: string;
    profiles: InstrumentProfile[];
}

export type InstrumentProfilePayload =
    InstrumentTradeConstraintsProfile | InstrumentFeeScheduleProfile | InstrumentContractSpecProfile;

export interface InstrumentTradeConstraintsProfile {
    profileType: "TRADE_CONSTRAINTS";
    constraints: InstrumentTradeConstraints;
}

export type InstrumentTradeConstraints =
    | TradeOpenConstraints
    | TradeLargeLimitedConstraints
    | TradeBuyClosedConstraints
    | TradeClosedConstraints
    | TradeUnknownConstraints;

export interface TradeOpenConstraints {
    kind: "OPEN";
    minBuyAmount?: Money;
    minSellQuantity?: number;
    buyStepAmount?: Money;
    sellStepQuantity?: number;
    sellStatus: SellStatus;
}

export interface TradeLargeLimitedConstraints {
    kind: "LARGE_LIMITED";
    maxBuyAmount: Money;
    minBuyAmount?: Money;
    minSellQuantity?: number;
    buyStepAmount?: Money;
    sellStepQuantity?: number;
    sellStatus: SellStatus;
}

export interface TradeBuyClosedConstraints {
    kind: "BUY_CLOSED";
    reason?: ClosedReason;
    sellStatus: SellStatus;
}

export interface TradeClosedConstraints {
    kind: "CLOSED";
    reason?: ClosedReason;
}

export interface TradeUnknownConstraints {
    kind: "UNKNOWN";
}

export type SellStatus = "OPEN" | "CLOSED" | "UNKNOWN";

export type ClosedReason = "SUSPENDED" | "PERIODIC_CLOSED" | "NOT_YET_OPEN";

export interface InstrumentFeeScheduleProfile {
    profileType: "FEE_SCHEDULE";
    schedule: InstrumentFeeSchedule;
}

export interface InstrumentFeeSchedule {
    currency: string;
    rules: InstrumentFeeRule[];
}

export type InstrumentFeeRule = ByAmountFeeRule | ByHoldingDaysFeeRule | FixedFeeRule | AnnualRateFeeRule;

export type InstrumentFeeType =
    | "TOTAL"
    | "COMMISSION"
    | "STAMP_DUTY"
    | "TRANSFER_FEE"
    | "PLATFORM_FEE"
    | "SUBSCRIPTION_FEE"
    | "REDEMPTION_FEE"
    | "MANAGEMENT_FEE"
    | "CUSTODY_FEE"
    | "SALES_SERVICE_FEE"
    | "TAX"
    | "OTHER";

export interface ByAmountFeeRule {
    kind: "BY_AMOUNT";
    type: InstrumentFeeType;
    rate: number;
    minFeeAmount?: Money;
    maxFeeAmount?: Money;
    minApplicableAmount?: Money;
    maxApplicableAmount?: Money;
}

export interface ByHoldingDaysFeeRule {
    kind: "BY_HOLDING_DAYS";
    type: InstrumentFeeType;
    rate: number;
    minHoldingDays?: number;
    maxHoldingDays?: number;
}

export interface FixedFeeRule {
    kind: "FIXED";
    type: InstrumentFeeType;
    fixedAmount: Money;
}

export interface AnnualRateFeeRule {
    kind: "ANNUAL_RATE";
    type: InstrumentFeeType;
    rate: number;
}

export interface InstrumentContractSpecProfile {
    profileType: "CONTRACT_SPEC";
    spec: InstrumentContractSpec;
}

export interface InstrumentContractSpec {
    lotSize?: number;
    priceTick?: number;
    contractMultiplier?: number;
}
