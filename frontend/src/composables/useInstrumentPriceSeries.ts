import { readonly, shallowRef, toRef, watch } from "vue";
import type { MaybeRefOrGetter } from "vue";
import { marketApi } from "@/lib/services";
import type { Candle, CandlePeriod } from "@/lib/types";
import { dateRangeEndingTodayByMonths, dateRangeEndingTodayByYears } from "@/lib/dateRanges";

export type InstrumentPriceRange = "1M" | "3M" | "6M" | "1Y" | "10Y";

/**
 * Owns the candle series shared by the price chart and instrument statistics.
 */
export function useInstrumentPriceSeries(instrumentIdSource: MaybeRefOrGetter<string>) {
    const instrumentId = toRef(instrumentIdSource);
    const period = shallowRef<CandlePeriod>("DAILY");
    const range = shallowRef<InstrumentPriceRange>("3M");
    const candles = shallowRef<Candle[]>([]);
    const loading = shallowRef(false);

    watch(
        [instrumentId, period, range],
        async ([currentInstrumentId, currentPeriod, currentRange], _, onCleanup) => {
            const controller = new AbortController();
            onCleanup(() => controller.abort());
            loading.value = true;
            try {
                candles.value = await marketApi.candles(
                    currentInstrumentId,
                    {
                        period: currentPeriod,
                        ...dateRange(currentRange),
                    },
                    controller.signal,
                );
            } catch {
                if (!controller.signal.aborted) {
                    candles.value = [];
                }
            } finally {
                if (!controller.signal.aborted) {
                    loading.value = false;
                }
            }
        },
        { immediate: true },
    );

    function selectPeriod(value: CandlePeriod) {
        period.value = value;
    }

    function selectRange(value: InstrumentPriceRange) {
        range.value = value;
    }

    return {
        candles: readonly(candles),
        loading: readonly(loading),
        period: readonly(period),
        range: readonly(range),
        selectPeriod,
        selectRange,
    };
}

function dateRange(range: InstrumentPriceRange): { start: string; end: string } {
    if (range === "10Y") {
        return dateRangeEndingTodayByYears(10);
    }
    const monthsByRange: Record<Exclude<InstrumentPriceRange, "10Y">, number> = {
        "1M": 1,
        "3M": 3,
        "6M": 6,
        "1Y": 12,
    };
    return dateRangeEndingTodayByMonths(monthsByRange[range]);
}
