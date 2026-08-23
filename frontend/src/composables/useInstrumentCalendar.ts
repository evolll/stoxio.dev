import { computed, readonly, ref, toRef, toValue, watch } from "vue";
import type { MaybeRefOrGetter } from "vue";
import { marketApi } from "@/lib/services";
import type { CalendarBucket } from "@/lib/types";

export type InstrumentCalendarPeriod = "day" | "week" | "month" | "year";

export interface InstrumentCalendarRange {
    start: string;
    end: string;
}

/**
 * Loads one instrument's calendar buckets while preventing a stale navigation request from changing
 * the current view.
 */
export function useInstrumentCalendar(instrumentId: MaybeRefOrGetter<string>) {
    const instrumentIdRef = toRef(instrumentId);
    const period = ref<InstrumentCalendarPeriod>("day");
    const buckets = ref<Map<string, CalendarBucket>>(new Map());
    let requestVersion = 0;

    const entries = computed(() =>
        Array.from(buckets.value.values()).sort((left, right) => {
            return left.date.localeCompare(right.date);
        }),
    );

    watch(instrumentIdRef, () => {
        requestVersion += 1;
        buckets.value = new Map();
        period.value = "day";
    });

    function selectPeriod(nextPeriod: InstrumentCalendarPeriod) {
        if (period.value === nextPeriod) {
            return;
        }
        requestVersion += 1;
        period.value = nextPeriod;
        buckets.value = new Map();
    }

    async function load(range: InstrumentCalendarRange, requestedPeriod = period.value) {
        const requestedInstrumentId = toValue(instrumentIdRef);
        const version = ++requestVersion;
        const response = await marketApi.calendar(requestedInstrumentId, requestedPeriod, range).catch(() => []);
        if (version !== requestVersion || requestedInstrumentId !== toValue(instrumentIdRef)) {
            return;
        }
        if (requestedPeriod === "day") {
            const next = new Map(buckets.value);
            response.forEach((bucket) => next.set(bucket.date, bucket));
            buckets.value = next;
            return;
        }
        buckets.value = new Map(response.map((bucket) => [bucket.date, bucket]));
    }

    return {
        period: readonly(period),
        entries,
        selectPeriod,
        load,
    };
}
