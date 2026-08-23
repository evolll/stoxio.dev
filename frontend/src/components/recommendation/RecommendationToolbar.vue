<script setup lang="ts">
import { useI18n } from "vue-i18n";
import type { AnalysisHorizon, RecommendationInstrumentType, RecommendationViewMode } from "@/lib/types";

defineProps<{
    instrumentType: RecommendationInstrumentType;
    horizon: AnalysisHorizon;
    view: RecommendationViewMode;
}>();

const emit = defineEmits<{
    selectInstrumentType: [value: RecommendationInstrumentType];
    selectHorizon: [value: AnalysisHorizon];
    selectView: [value: RecommendationViewMode];
}>();

const { t } = useI18n();

const instrumentTypes: RecommendationInstrumentType[] = ["STOCK", "ETF", "FUND"];
const horizons: AnalysisHorizon[] = ["SHORT", "MEDIUM", "LONG"];
const views: RecommendationViewMode[] = ["PERSONALIZED", "BASE"];
</script>

<template>
  <div class="flex flex-col gap-3 pb-4 lg:flex-row lg:items-center lg:justify-between">
    <div class="flex items-center gap-1" role="tablist" :aria-label="t('recommendation.instrumentType')">
      <button
        v-for="item in instrumentTypes"
        :key="item"
        type="button"
        class="min-w-20 rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
        :class="
          instrumentType === item
            ? 'bg-foreground text-background'
            : 'text-muted-foreground hover:bg-muted/60 hover:text-foreground'
        "
        :aria-selected="instrumentType === item"
        role="tab"
        @click="emit('selectInstrumentType', item)"
      >
        {{ t(`recommendation.type.${item}`) }}
      </button>
    </div>

    <div class="flex flex-wrap items-center gap-2 sm:justify-end">
      <div class="flex items-center rounded-md bg-muted/50 p-0.5" role="tablist" :aria-label="t('recommendation.view')">
        <button
          v-for="item in views"
          :key="item"
          type="button"
          class="min-w-20 rounded px-3 py-1.5 text-xs font-medium transition-colors"
          :class="view === item ? 'bg-background text-foreground' : 'text-muted-foreground hover:text-foreground'"
          :aria-selected="view === item"
          role="tab"
          @click="emit('selectView', item)"
        >
          {{ t(`recommendation.viewLabel.${item}`) }}
        </button>
      </div>

      <div
        class="flex items-center rounded-md bg-muted/50 p-0.5"
        role="tablist"
        :aria-label="t('recommendation.horizon')"
      >
        <button
          v-for="item in horizons"
          :key="item"
          type="button"
          class="min-w-20 rounded px-3 py-1.5 text-xs font-medium transition-colors"
          :class="horizon === item ? 'bg-background text-foreground' : 'text-muted-foreground hover:text-foreground'"
          :aria-selected="horizon === item"
          role="tab"
          @click="emit('selectHorizon', item)"
        >
          {{ t(`recommendation.horizonLabel.${item}`) }}
        </button>
      </div>
    </div>
  </div>
</template>
