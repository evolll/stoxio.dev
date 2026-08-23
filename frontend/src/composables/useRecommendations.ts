import { computed, readonly, shallowRef, watch } from "vue";
import { recommendationApi } from "@/lib/services";
import type {
    AnalysisHorizon,
    RecommendationInstrumentType,
    RecommendationList,
    RecommendationViewMode,
} from "@/lib/types";

export function useRecommendations() {
    const instrumentType = shallowRef<RecommendationInstrumentType>("STOCK");
    const horizon = shallowRef<AnalysisHorizon>("MEDIUM");
    const view = shallowRef<RecommendationViewMode>("PERSONALIZED");
    const result = shallowRef<RecommendationList | null>(null);
    const loading = shallowRef(false);
    const error = shallowRef("");
    const reloadToken = shallowRef(0);

    const candidates = computed(() => result.value?.candidates ?? []);

    watch(
        [instrumentType, horizon, view, reloadToken],
        async ([nextType, nextHorizon, nextView], _previous, onCleanup) => {
            const controller = new AbortController();
            onCleanup(() => controller.abort());
            loading.value = true;
            error.value = "";
            try {
                result.value = await recommendationApi.list(nextType, nextHorizon, nextView, controller.signal);
            } catch {
                if (!controller.signal.aborted) {
                    result.value = null;
                    error.value = "LOAD_FAILED";
                }
            } finally {
                if (!controller.signal.aborted) {
                    loading.value = false;
                }
            }
        },
        { immediate: true },
    );

    function selectInstrumentType(value: RecommendationInstrumentType) {
        instrumentType.value = value;
    }

    function selectHorizon(value: AnalysisHorizon) {
        horizon.value = value;
    }

    function selectView(value: RecommendationViewMode) {
        view.value = value;
    }

    function reload() {
        reloadToken.value += 1;
    }

    return {
        instrumentType: readonly(instrumentType),
        horizon: readonly(horizon),
        view: readonly(view),
        result: readonly(result),
        candidates,
        loading: readonly(loading),
        error: readonly(error),
        selectInstrumentType,
        selectHorizon,
        selectView,
        reload,
    };
}
