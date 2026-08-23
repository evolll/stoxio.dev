<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { ChevronDown, Loader2 } from "lucide-vue-next";
import type { HoldingLot, Money } from "@/lib/types";
import { formatMoney, formatNumber, formatSignedMoney, trendClass } from "@/lib/format";

const props = defineProps<{
    lots: HoldingLot[];
    currentPrice?: Money | null;
    expanded: boolean;
    loading: boolean;
}>();

const emit = defineEmits<{
    toggle: [];
}>();

const { t } = useI18n();

const rows = computed(() =>
    props.lots.map((lot, index) => ({
        lot,
        key: `${lot.instrumentId}:${lot.acquiredDate}:${lot.quantity}:${lot.costPrice.amount}:${index}`,
        profitLoss: profitLossOf(lot),
        holdingDays: holdingDaysOf(lot.acquiredDate),
    })),
);

function profitLossOf(lot: HoldingLot): Money | null {
    const price = props.currentPrice;
    if (price == null) {
        return null;
    }
    return {
        amount: (price.amount - lot.costPrice.amount) * lot.quantity,
        currency: price.currency,
    };
}

function holdingDaysOf(acquiredDate: string): number {
    const acquired = new Date(`${acquiredDate}T00:00:00Z`);
    if (Number.isNaN(acquired.getTime())) {
        return 0;
    }
    const now = new Date();
    const today = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
    const elapsed = today - acquired.getTime();
    return Math.max(1, Math.floor(elapsed / MS_PER_DAY) + 1);
}

const MS_PER_DAY = 24 * 60 * 60 * 1000;
</script>

<template>
  <div>
    <button
      type="button"
      class="hover-surface mb-2 flex w-full items-center justify-between rounded-lg px-2 py-1.5"
      :aria-expanded="expanded"
      @click="emit('toggle')"
    >
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ t("instrument.positionLots") }}
      </span>
      <span class="inline-flex items-center gap-2 text-xs tabular-nums text-muted-foreground">
        <Loader2 v-if="loading" class="size-3.5 animate-spin" />
        <span v-else-if="expanded || rows.length > 0">{{ rows.length }}</span>
        <ChevronDown class="size-4 transition-transform" :class="{ 'rotate-180': expanded }" />
      </span>
    </button>

    <div v-if="expanded && loading" class="space-y-2">
      <div class="skeleton h-12 rounded-lg" />
      <div class="skeleton h-12 rounded-lg" />
    </div>
    <div v-else-if="expanded && rows.length" class="overflow-hidden rounded-lg border border-border/60">
      <div
        v-for="row in rows"
        :key="row.key"
        class="grid grid-cols-[1fr_auto] gap-3 border-b border-border/40 px-3 py-2 last:border-b-0 sm:grid-cols-[1fr_auto_auto_auto]"
      >
        <div class="min-w-0">
          <div class="text-sm font-medium tabular-nums text-foreground">{{ row.lot.acquiredDate }}</div>
          <div class="text-sm text-muted-foreground">
            {{ t("instrument.holdingDays", { count: row.holdingDays }) }}
          </div>
        </div>
        <div class="text-right">
          <div class="text-[10px] uppercase tracking-wider text-muted-foreground">
            {{ t("instrument.lotQuantity") }}
          </div>
          <div class="text-sm tabular-nums text-foreground">{{ formatNumber(row.lot.quantity, 0) }}</div>
        </div>
        <div class="hidden text-right sm:block">
          <div class="text-[10px] uppercase tracking-wider text-muted-foreground">{{ t("instrument.lotCost") }}</div>
          <div class="text-sm tabular-nums text-foreground">{{ formatMoney(row.lot.costPrice) }}</div>
        </div>
        <div class="hidden text-right sm:block">
          <div class="text-[10px] uppercase tracking-wider text-muted-foreground">
            {{ t("instrument.lotProfitLoss") }}
          </div>
          <div class="text-sm tabular-nums" :class="trendClass(row.profitLoss)">
            {{ formatSignedMoney(row.profitLoss) }}
          </div>
        </div>
        <div class="col-span-2 grid grid-cols-2 gap-3 sm:hidden">
          <div>
            <div class="text-[10px] uppercase tracking-wider text-muted-foreground">{{ t("instrument.lotCost") }}</div>
            <div class="text-sm tabular-nums text-foreground">{{ formatMoney(row.lot.costPrice) }}</div>
          </div>
          <div class="text-right">
            <div class="text-[10px] uppercase tracking-wider text-muted-foreground">
              {{ t("instrument.lotProfitLoss") }}
            </div>
            <div class="text-sm tabular-nums" :class="trendClass(row.profitLoss)">
              {{ formatSignedMoney(row.profitLoss) }}
            </div>
          </div>
        </div>
      </div>
    </div>
    <p
      v-else-if="expanded"
      class="rounded-lg border border-dashed border-border/60 py-4 text-center text-sm text-muted-foreground"
    >
      {{ t("instrument.noPositionLots") }}
    </p>
  </div>
</template>
