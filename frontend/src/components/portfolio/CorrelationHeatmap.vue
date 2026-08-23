<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import type { CSSProperties } from "vue";
import type { PortfolioCorrelation } from "@/lib/types";
import { instrumentNameOrCode, splitInstrumentId } from "@/lib/instrument";
import MetricHelpLabel from "@/components/metrics/MetricHelpLabel.vue";

const props = defineProps<{
    correlations: readonly PortfolioCorrelation[];
    instrumentNames?: ReadonlyMap<string, string>;
}>();

const { t } = useI18n();

const instrumentIds = computed(() => {
    const ids = new Set<string>();
    for (const pair of props.correlations) {
        ids.add(pair.firstInstrumentId);
        ids.add(pair.secondInstrumentId);
    }
    return [...ids].sort((left, right) => instrumentCode(left).localeCompare(instrumentCode(right)));
});

const correlationLookup = computed(() => {
    const values = new Map<string, PortfolioCorrelation>();
    for (const pair of props.correlations) {
        values.set(pairKey(pair.firstInstrumentId, pair.secondInstrumentId), pair);
    }
    return values;
});

const orderedPairs = computed(() => {
    return [...props.correlations].sort((left, right) => Math.abs(right.correlation) - Math.abs(left.correlation));
});

function instrumentCode(instrumentId: string): string {
    return splitInstrumentId(instrumentId).code;
}

function instrumentLabel(instrumentId: string): string {
    return instrumentNameOrCode(instrumentId, props.instrumentNames?.get(instrumentId));
}

function pairKey(firstInstrumentId: string, secondInstrumentId: string): string {
    return [firstInstrumentId, secondInstrumentId].sort().join("|");
}

function correlation(firstInstrumentId: string, secondInstrumentId: string): number | null {
    if (firstInstrumentId === secondInstrumentId) {
        return 1;
    }
    return correlationLookup.value.get(pairKey(firstInstrumentId, secondInstrumentId))?.correlation ?? null;
}

function cellStyle(value: number | null): CSSProperties {
    if (value == null) {
        return { backgroundColor: "var(--muted)" };
    }
    const strength = Math.round(10 + Math.abs(value) * 38);
    const color = value >= 0 ? "var(--primary)" : "var(--destructive)";
    return { backgroundColor: `color-mix(in srgb, ${color} ${strength}%, transparent)` };
}

function cellTitle(firstInstrumentId: string, secondInstrumentId: string, value: number | null): string {
    if (value == null) {
        return t("analytics.correlationUnavailable");
    }
    const pair = correlationLookup.value.get(pairKey(firstInstrumentId, secondInstrumentId));
    const commonDays = pair?.commonDays;
    const suffix = commonDays == null ? "" : ` · ${t("analytics.commonDays", { count: commonDays })}`;
    return `${instrumentLabel(firstInstrumentId)} (${instrumentCode(firstInstrumentId)}) / ${instrumentLabel(secondInstrumentId)} (${instrumentCode(secondInstrumentId)}): ${value.toFixed(3)}${suffix}`;
}
</script>

<template>
  <section :aria-label="t('portfolio.performance.correlations')">
    <div class="text-xs font-semibold uppercase text-muted-foreground">
      <MetricHelpLabel
        :label="t('portfolio.performance.correlations')"
        :description="t('analytics.descriptions.correlation')"
      />
    </div>

    <div class="mt-3 hidden overflow-x-auto sm:block">
      <table class="border-separate border-spacing-1 text-xs tabular-nums">
        <thead>
          <tr>
            <th class="w-16" />
            <th
              v-for="instrumentId in instrumentIds"
              :key="`header-${instrumentId}`"
              class="min-w-12 px-1 pb-1 text-center font-mono text-[10px] font-medium text-muted-foreground"
            >
              <span class="block max-w-20 truncate" :title="instrumentLabel(instrumentId)">
                {{ instrumentLabel(instrumentId) }}
              </span>
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="rowInstrumentId in instrumentIds" :key="`row-${rowInstrumentId}`">
            <th class="pr-2 text-right font-mono text-[10px] font-medium text-muted-foreground">
              <span class="block max-w-20 truncate" :title="instrumentLabel(rowInstrumentId)">
                {{ instrumentLabel(rowInstrumentId) }}
              </span>
            </th>
            <td v-for="columnInstrumentId in instrumentIds" :key="`${rowInstrumentId}-${columnInstrumentId}`">
              <div
                class="flex size-10 items-center justify-center rounded-sm text-[10px] font-medium text-foreground"
                :style="cellStyle(correlation(rowInstrumentId, columnInstrumentId))"
                :title="
                  cellTitle(rowInstrumentId, columnInstrumentId, correlation(rowInstrumentId, columnInstrumentId))
                "
              >
                {{ correlation(rowInstrumentId, columnInstrumentId)?.toFixed(2) ?? "--" }}
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="mt-3 space-y-2 sm:hidden">
      <div
        v-for="pair in orderedPairs"
        :key="`${pair.firstInstrumentId}-${pair.secondInstrumentId}`"
        class="grid grid-cols-[minmax(0,1fr)_4rem] items-center gap-3"
      >
        <div class="min-w-0">
          <div class="truncate font-mono text-sm text-foreground">
            {{ instrumentLabel(pair.firstInstrumentId) }} / {{ instrumentLabel(pair.secondInstrumentId) }}
          </div>
          <div class="mt-1 h-1.5 bg-muted/55">
            <div
              class="h-full"
              :class="pair.correlation >= 0 ? 'bg-primary/70' : 'bg-destructive/70'"
              :style="{ width: `${Math.max(Math.abs(pair.correlation) * 100, 2)}%` }"
            />
          </div>
        </div>
        <span class="text-right text-sm tabular-nums text-muted-foreground">{{ pair.correlation.toFixed(3) }}</span>
      </div>
    </div>
  </section>
</template>
