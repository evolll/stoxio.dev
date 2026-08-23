<script setup lang="ts">
import { computed, ref, shallowRef, useTemplateRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Loader2 } from "lucide-vue-next";
import { marketApi } from "@/lib/services";
import type { Candle, DirectiveSnapshot, Quote } from "@/lib/types";
import { formatMoney, formatPercent, trendClass } from "@/lib/format";
import { instrumentTypeKey, splitInstrumentId } from "@/lib/instrument";
import { dateWindowEndingAt, daysForPeriod, temporalSnapshot } from "@/lib/directiveSnapshots";
import { usePrefsStore } from "@/stores/prefs";
import PriceChart from "@/components/PriceChart.vue";
import ZoomControls from "@/components/chat/ZoomControls.vue";
import { Card, CardContent } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";

const props = defineProps<{
    instrumentId: string;
    period: string;
    snapshot?: DirectiveSnapshot;
}>();

const emit = defineEmits<{ open: [instrumentId: string] }>();

const prefs = usePrefsStore();
const { t } = useI18n();
const candles = ref<Candle[]>([]);
const quote = ref<Quote | null>(null);
const instrumentName = ref<string | null>(null);
const loading = shallowRef(true);
const zoom = shallowRef(1);
const chartRef = useTemplateRef<InstanceType<typeof PriceChart>>("chart");

const split = computed(() => splitInstrumentId(props.instrumentId));
const temporal = computed(() => temporalSnapshot(props.snapshot));

async function fetchData() {
    loading.value = true;
    zoom.value = 1;
    const days = daysForPeriod(props.period);
    const window = dateWindowEndingAt(temporal.value?.asOfDate, days);
    try {
        const [c, q, inst] = await Promise.all([
            marketApi.candles(props.instrumentId, window).catch(() => [] as Candle[]),
            marketApi.quote(props.instrumentId, prefs.displayCurrency, temporal.value?.asOfDate).catch(() => null),
            marketApi.instrument(props.instrumentId).catch(() => null),
        ]);
        candles.value = c ?? [];
        quote.value = q;
        instrumentName.value = inst?.name ?? null;
    } finally {
        loading.value = false;
    }
}

function zoomIn() {
    if (zoom.value >= 2.5) {
        return;
    }
    zoom.value += 0.25;
    chartRef.value?.zoomIn();
}

function zoomOut() {
    if (zoom.value <= 0.75) {
        return;
    }
    zoom.value -= 0.25;
    chartRef.value?.zoomOut();
}

function resetZoom() {
    zoom.value = 1;
    chartRef.value?.resetZoom();
}

watch(() => [props.instrumentId, props.period, temporal.value?.asOfDate, prefs.displayCurrency], fetchData, {
    immediate: true,
});
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-3 py-3">
      <div class="flex items-start justify-between gap-2">
        <button class="flex min-w-0 items-center gap-2 text-left hover:underline" @click="emit('open', instrumentId)">
          <span class="text-base font-bold">{{ split.code }}</span>
          <span v-if="instrumentName" class="truncate text-sm text-muted-foreground">{{ instrumentName }}</span>
          <Badge v-if="split.type" variant="outline" class="shrink-0 text-[10px]">
            {{ t(instrumentTypeKey(split.type)) }}
          </Badge>
        </button>
        <div class="flex shrink-0 items-center gap-2">
          <span
            v-if="quote"
            class="hidden text-sm font-semibold tabular-nums sm:inline"
            :class="trendClass(quote.changePercent)"
          >
            {{ formatMoney(quote.last) }} {{ formatPercent(quote.changePercent) }}
          </span>
          <Badge variant="secondary" class="text-[10px]">{{ period }}</Badge>
        </div>
      </div>
      <div class="flex items-center justify-between gap-2 border-y border-border/40 py-1">
        <span
          v-if="quote"
          class="text-sm font-semibold tabular-nums sm:hidden"
          :class="trendClass(quote.changePercent)"
        >
          {{ formatMoney(quote.last) }} {{ formatPercent(quote.changePercent) }}
        </span>
        <span v-else />
        <ZoomControls
          :zoom="zoom"
          :min-zoom="0.75"
          :max-zoom="2.5"
          @zoom-in="zoomIn"
          @zoom-out="zoomOut"
          @reset="resetZoom"
        />
      </div>
      <div v-if="loading" class="flex h-[220px] items-center justify-center">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <PriceChart v-else ref="chart" bare :candles="candles" :height="220" />
      <div class="mt-1 text-right">
        <button
          class="text-xs text-muted-foreground transition-colors hover:text-primary"
          @click="emit('open', instrumentId)"
        >
          {{ t("chat.viewFullDetails") }} →
        </button>
      </div>
    </CardContent>
  </Card>
</template>
