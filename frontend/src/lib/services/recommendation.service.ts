import {apiGet} from '../api'
import type {AnalysisHorizon, RecommendationInstrumentType, RecommendationList} from '../types'

export const recommendationApi = {
  list: (
    instrumentType: RecommendationInstrumentType,
    horizon: AnalysisHorizon,
    signal?: AbortSignal,
  ) => apiGet<RecommendationList>(
    '/recommendations',
    {instrumentType, horizon},
    {noCache: true, signal},
  ),
}
