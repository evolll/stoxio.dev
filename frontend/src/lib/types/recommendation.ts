import type {PerformanceMetricStatus, PerformanceSnapshot} from './performance'

export type RecommendationInstrumentType = 'STOCK' | 'ETF' | 'FUND'
export type AnalysisHorizon = 'SHORT' | 'MEDIUM' | 'LONG'

export interface RecommendationFactor {
  name: string
  rawValue: number | null
  normalizedScore: number | null
  contribution: number | null
  status: PerformanceMetricStatus
}

export interface RecommendationRecallReason {
  type: string
  source: string
  sourceReference: string | null
}

export type RecommendationEligibility = 'COMPLETE' | 'DEGRADED' | 'INELIGIBLE'
export type RecommendationQualityStatus =
  | 'AVAILABLE'
  | 'PARTIAL'
  | 'STALE'
  | 'UNAVAILABLE'
  | 'CONFLICTING'
  | 'NOT_APPLICABLE'

export interface RecommendationQualityDimension {
  name: string
  status: RecommendationQualityStatus
  source: string | null
  dataAsOf: string | null
  actualObservations: number | null
  requiredObservations: number | null
  reason: string | null
}

export interface RecommendationDataQuality {
  eligibility: RecommendationEligibility
  dimensions: RecommendationQualityDimension[]
}

export interface RecommendationCandidate {
  instrumentId: string
  instrumentName: string
  category: string | null
  horizon: AnalysisHorizon
  rank: number
  score: number
  recallReasons: RecommendationRecallReason[]
  performance: PerformanceSnapshot
  factors: RecommendationFactor[]
  quality: RecommendationDataQuality
}

export interface RecommendationList {
  instrumentType: RecommendationInstrumentType
  horizon: AnalysisHorizon
  dataDate: string
  modelVersion: string
  stateGeneration: number
  editionResourceId: string
  candidates: RecommendationCandidate[]
}
