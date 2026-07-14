<script setup lang="ts">
import {useI18n} from 'vue-i18n'
import type {AnalysisHorizon, RecommendationInstrumentType} from '@/lib/types'

defineProps<{
  instrumentType: RecommendationInstrumentType
  horizon: AnalysisHorizon
}>()

const emit = defineEmits<{
  selectInstrumentType: [value: RecommendationInstrumentType]
  selectHorizon: [value: AnalysisHorizon]
}>()

const {t} = useI18n()

const instrumentTypes: RecommendationInstrumentType[] = ['STOCK', 'ETF', 'FUND']
const horizons: AnalysisHorizon[] = ['SHORT', 'MEDIUM', 'LONG']
</script>

<template>
  <div class="flex flex-col gap-3 pb-4 sm:flex-row sm:items-center sm:justify-between">
    <div class="flex items-center gap-1" role="tablist" :aria-label="t('recommendation.instrumentType')">
      <button
        v-for="item in instrumentTypes"
        :key="item"
        type="button"
        class="min-w-20 rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
        :class="instrumentType === item
          ? 'bg-foreground text-background'
          : 'text-muted-foreground hover:bg-muted/60 hover:text-foreground'"
        :aria-selected="instrumentType === item"
        role="tab"
        @click="emit('selectInstrumentType', item)"
      >
        {{ t(`recommendation.type.${item}`) }}
      </button>
    </div>

    <div class="flex items-center rounded-md bg-muted/50 p-0.5" role="tablist" :aria-label="t('recommendation.horizon')">
      <button
        v-for="item in horizons"
        :key="item"
        type="button"
        class="min-w-20 rounded px-3 py-1.5 text-xs font-medium transition-colors"
        :class="horizon === item
          ? 'bg-background text-foreground'
          : 'text-muted-foreground hover:text-foreground'"
        :aria-selected="horizon === item"
        role="tab"
        @click="emit('selectHorizon', item)"
      >
        {{ t(`recommendation.horizonLabel.${item}`) }}
      </button>
    </div>
  </div>
</template>
