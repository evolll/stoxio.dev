import { computed, readonly, ref, shallowRef, toRef, toValue, watch } from "vue";
import type { MaybeRefOrGetter } from "vue";
import { marketApi, portfolioApi } from "@/lib/services";
import type { Instrument, Position, Quote, TradingDay } from "@/lib/types";
import { splitInstrumentId } from "@/lib/instrument";

export interface UseInstrumentOverviewOptions {
    instrumentId: MaybeRefOrGetter<string>;
    currency: MaybeRefOrGetter<string | undefined>;
}

/**
 * Owns the resources required to render the instrument detail core content.
 */
export function useInstrumentOverview(options: UseInstrumentOverviewOptions) {
    const instrumentId = toRef(options.instrumentId);
    const currency = toRef(options.currency);
    const instrument = ref<Instrument | null>(null);
    const quote = ref<Quote | null>(null);
    const position = ref<Position | null>(null);
    const tradingDay = ref<TradingDay | null>(null);
    const loading = shallowRef(false);
    const failed = shallowRef(false);

    const hasContent = computed(() => instrument.value !== null || quote.value !== null);

    watch(
        [instrumentId, currency],
        async ([currentInstrumentId, currentCurrency], _, onCleanup) => {
            const controller = new AbortController();
            onCleanup(() => controller.abort());
            instrument.value = null;
            quote.value = null;
            position.value = null;
            tradingDay.value = null;
            loading.value = true;
            failed.value = false;

            const region = splitInstrumentId(currentInstrumentId).region;
            const [instrumentResult, quoteResult, positionResult, tradingDayResult] = await Promise.allSettled([
                marketApi.instrument(currentInstrumentId, controller.signal),
                marketApi.quote(currentInstrumentId, currentCurrency, undefined, controller.signal),
                portfolioApi.position(currentInstrumentId, controller.signal),
                marketApi.tradingDay(region, undefined, controller.signal),
            ]);
            if (controller.signal.aborted) {
                return;
            }

            instrument.value = valueOrNull(instrumentResult);
            quote.value = valueOrNull(quoteResult);
            position.value = valueOrNull(positionResult);
            tradingDay.value = valueOrNull(tradingDayResult);
            failed.value = !hasContent.value;
            loading.value = false;
        },
        { immediate: true },
    );

    async function refreshPosition() {
        const currentInstrumentId = toValue(instrumentId);
        position.value = await portfolioApi.position(currentInstrumentId).catch(() => null);
    }

    return {
        instrument: readonly(instrument),
        quote: readonly(quote),
        position: readonly(position),
        tradingDay: readonly(tradingDay),
        loading: readonly(loading),
        failed: readonly(failed),
        hasContent,
        refreshPosition,
    };
}

function valueOrNull<T>(result: PromiseSettledResult<T>): T | null {
    return result.status === "fulfilled" ? result.value : null;
}
