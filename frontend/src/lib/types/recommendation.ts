import type { PerformanceMetricStatus, PerformanceSnapshot } from "./performance";

export type RecommendationInstrumentType = "STOCK" | "ETF" | "FUND";
export type AnalysisHorizon = "SHORT" | "MEDIUM" | "LONG";
export type RecommendationViewMode = "BASE" | "PERSONALIZED";

export interface RecommendationPersonalization {
    baseRank: number;
    baseScore: number;
    riskAdjustment: number;
    diversificationAdjustment: number;
    marginalRiskAdjustment: number;
    existingPositionWeight: number;
    categoryExposure: number;
    candidateCorrelation: number | null;
    annualizedVolatilityChange: number | null;
}

export interface RecommendationFactor {
    name: string;
    rawValue: number | null;
    normalizedScore: number | null;
    contribution: number | null;
    status: PerformanceMetricStatus;
}

export interface RecommendationRecallReason {
    type: string;
}

export type RecommendationEligibility = "COMPLETE" | "DEGRADED" | "INELIGIBLE";
export type RecommendationQualityStatus =
    "AVAILABLE" | "PARTIAL" | "STALE" | "UNAVAILABLE" | "CONFLICTING" | "NOT_APPLICABLE";

export interface RecommendationQualityDimension {
    name: string;
    status: RecommendationQualityStatus;
    dataAsOf: string | null;
    actualObservations: number | null;
    requiredObservations: number | null;
    reason: string | null;
}

export interface RecommendationDataQuality {
    eligibility: RecommendationEligibility;
    dimensions: RecommendationQualityDimension[];
}

export interface RecommendationCandidate {
    instrumentId: string;
    instrumentName: string;
    category: string | null;
    horizon: AnalysisHorizon;
    rank: number;
    score: number;
    recallReasons: RecommendationRecallReason[];
    performance: PerformanceSnapshot;
    factors: RecommendationFactor[];
    quality: RecommendationDataQuality;
    personalization: RecommendationPersonalization | null;
}

export interface RecommendationList {
    instrumentType: RecommendationInstrumentType;
    horizon: AnalysisHorizon;
    dataDate: string;
    view: RecommendationViewMode;
    stateGeneration: number;
    editionResourceId: string | null;
    candidates: RecommendationCandidate[];
}
