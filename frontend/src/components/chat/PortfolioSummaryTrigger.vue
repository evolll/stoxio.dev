<script setup lang="ts">
import { onActivated, onMounted, shallowRef, watch } from "vue";
import { ChevronDown, ChevronUp, Wallet } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import { formatCompactMoney, formatPercent, trendClass } from "@/lib/format";
import { portfolioApi } from "@/lib/services";
import type { PortfolioSummary } from "@/lib/types";
import { usePrefsStore } from "@/stores/prefs";

defineOptions({ name: "PortfolioSummaryTrigger" });

const props = withDefaults(
    defineProps<{
        expanded?: boolean;
    }>(),
    {
        expanded: false,
    },
);
const emit = defineEmits<{ toggle: [] }>();

const { t } = useI18n();
const prefs = usePrefsStore();
const summary = shallowRef<PortfolioSummary | null>(null);
const loading = shallowRef(true);

async function loadSummary() {
    loading.value = true;
    try {
        summary.value = await portfolioApi.summary();
    } catch {
        // Non-fatal
    } finally {
        loading.value = false;
    }
}

watch(() => prefs.displayCurrency, loadSummary);
onMounted(() => {
    void loadSummary();
});
onActivated(() => {
    if (!loading.value) {
        void loadSummary();
    }
});
</script>

<template>
  <button
    type="button"
    class="hover-surface flex min-w-0 items-center gap-2 rounded-md px-2 py-1.5 text-left transition-colors"
    :aria-label="t('nav.portfolio')"
    aria-controls="mobile-portfolio-panel"
    :aria-expanded="props.expanded"
    :title="t('nav.portfolio')"
    @click="emit('toggle')"
  >
    <Wallet class="size-4 shrink-0 text-muted-foreground" />
    <span class="min-w-0 flex-1">
      <span class="block text-[10px] font-medium text-muted-foreground">
        {{ t("dashboard.totalValue") }}
      </span>
      <span v-if="loading" class="skeleton mt-1 block h-4 w-24 rounded-sm" />
      <span v-else class="block truncate text-sm font-semibold tabular-nums text-foreground">
        {{ formatCompactMoney(summary?.totalValue) }}
      </span>
    </span>
    <span
      v-if="!loading && summary?.total?.percent != null"
      class="shrink-0 text-xs font-semibold tabular-nums"
      :class="trendClass(summary?.total?.percent)"
    >
      {{ formatPercent(summary?.total?.percent) }}
    </span>
    <ChevronUp v-if="props.expanded" class="size-4 shrink-0 text-muted-foreground" />
    <ChevronDown v-else class="size-4 shrink-0 text-muted-foreground" />
  </button>
</template>
