import { apiGet } from "../api";
import type {
    AnalysisHorizon,
    RecommendationInstrumentType,
    RecommendationList,
    RecommendationViewMode,
} from "../types";

export const recommendationApi = {
    list: (
        instrumentType: RecommendationInstrumentType,
        horizon: AnalysisHorizon,
        view: RecommendationViewMode,
        signal?: AbortSignal,
    ) => apiGet<RecommendationList>("/recommendations", { instrumentType, horizon, view }, { noCache: true, signal }),
};
