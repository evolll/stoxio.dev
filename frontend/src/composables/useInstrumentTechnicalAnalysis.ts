import { readonly, ref, shallowRef, toRef, toValue, watch } from "vue";
import type { MaybeRefOrGetter } from "vue";
import { marketApi } from "@/lib/services";
import type { TechnicalAnalysis } from "@/lib/types";

export interface UseInstrumentTechnicalAnalysisOptions {
    instrumentId: MaybeRefOrGetter<string>;
    currency: MaybeRefOrGetter<string | undefined>;
    enabled: MaybeRefOrGetter<boolean>;
}

/**
 * Keeps fixed-policy technical-analysis loading separate from the instrument page composition.
 */
export function useInstrumentTechnicalAnalysis(options: UseInstrumentTechnicalAnalysisOptions) {
    const instrumentId = toRef(options.instrumentId);
    const currency = toRef(options.currency);
    const enabled = toRef(options.enabled);
    const snapshot = ref<TechnicalAnalysis | null>(null);
    const loading = shallowRef(false);
    let requestVersion = 0;

    async function reload() {
        const currentInstrumentId = toValue(instrumentId);
        const currentCurrency = toValue(currency);
        if (!toValue(enabled)) {
            requestVersion += 1;
            snapshot.value = null;
            loading.value = false;
            return;
        }
        const version = ++requestVersion;
        loading.value = true;
        const response = await marketApi.technicalAnalysis(currentInstrumentId, currentCurrency).catch(() => null);
        if (version !== requestVersion) {
            return;
        }
        snapshot.value = response;
        loading.value = false;
    }

    watch(
        [instrumentId, currency, enabled],
        () => {
            void reload();
        },
        { immediate: true },
    );

    return {
        snapshot: readonly(snapshot),
        loading: readonly(loading),
        reload,
    };
}
