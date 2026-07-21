<script setup lang="ts">
import {computed, ref, shallowRef, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {macroApi} from '@/lib/services'
import type {MacroDataPoint} from '@/lib/types'
import {formatNumber} from '@/lib/format'
import {
  MACRO_INDICATORS,
  MACRO_REGIONS,
  formatMacroValue,
  type MacroIndicatorKey,
  type MacroRegion,
} from '@/lib/macro'
import MacroHistoryPanel from '@/components/macro/MacroHistoryPanel.vue'
import MacroIndicatorTable from '@/components/macro/MacroIndicatorTable.vue'
import MacroRegionSelector from '@/components/macro/MacroRegionSelector.vue'
import MacroYieldCurve from '@/components/macro/MacroYieldCurve.vue'

const {t} = useI18n()

const selectedRegion = shallowRef<MacroRegion>('CN')
const selectedIndicator = shallowRef<MacroIndicatorKey>('GDP')
const latest = ref<MacroDataPoint[]>([])
const history = ref<MacroDataPoint[]>([])
const loading = shallowRef(false)
const historyLoading = shallowRef(false)
const error = shallowRef('')
let regionRequest = 0
let historyRequest = 0

const selectedRegionName = computed(() => t(`macro.regions.${selectedRegion.value}`))
const selectedPoint = computed(() =>
  latest.value.find((point) => point.indicator === selectedIndicator.value) ?? null,
)
const availableCount = computed(() => latest.value.length)
const latestDate = computed(() =>
  latest.value.reduce((latestValue, point) => point.date > latestValue ? point.date : latestValue, ''),
)
const totalIndicatorCount = MACRO_INDICATORS.length

async function loadRegion() {
  const token = ++regionRequest
  loading.value = true
  error.value = ''
  latest.value = []
  history.value = []
  try {
    const points = await macroApi.latest(selectedRegion.value)
    if (token !== regionRequest) {
      return
    }
    latest.value = points ?? []
  } catch {
    if (token === regionRequest) {
      error.value = t('macro.loadFailed')
      latest.value = []
    }
  } finally {
    if (token === regionRequest) {
      loading.value = false
    }
  }
}

async function loadHistory() {
  const token = ++historyRequest
  historyLoading.value = false
  history.value = []
  const point = selectedPoint.value
  if (!point) {
    return
  }
  historyLoading.value = true
  try {
    const points = await macroApi.indicatorHistory(
      selectedRegion.value,
      selectedIndicator.value,
      60,
    )
    if (token === historyRequest) {
      history.value = points ?? []
    }
  } catch {
    if (token === historyRequest) {
      history.value = []
    }
  } finally {
    if (token === historyRequest) {
      historyLoading.value = false
    }
  }
}

function selectRegion(region: MacroRegion) {
  if (selectedRegion.value === region) {
    return
  }
  selectedRegion.value = region
}

function selectIndicator(indicator: MacroIndicatorKey) {
  selectedIndicator.value = indicator
}

watch(selectedRegion, () => {
  selectedIndicator.value = 'GDP'
  void loadRegion()
}, {immediate: true})

watch([selectedIndicator, selectedPoint], () => {
  void loadHistory()
}, {immediate: true})
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div class="mx-auto max-w-7xl">
        <header>
          <div>
            <h1 class="font-display text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
              {{ t('macro.title') }}
            </h1>
            <p class="mt-2 max-w-2xl text-sm text-muted-foreground">{{ t('macro.subtitle') }}</p>
          </div>
        </header>

        <MacroRegionSelector
          class="mt-7"
          :regions="MACRO_REGIONS"
          :selected-region="selectedRegion"
          @select="selectRegion"
        />

        <section class="mt-8 flex flex-wrap items-end justify-between gap-5">
          <div>
            <div class="flex items-baseline gap-2">
              <h2 class="font-display text-xl font-semibold">{{ selectedRegionName }}</h2>
              <span class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">{{ selectedRegion }}</span>
            </div>
            <div class="mt-1 text-xs text-muted-foreground">
              {{ latestDate ? t('macro.latestDate', {date: latestDate}) : t('macro.noLatestDate') }}
            </div>
          </div>
          <div class="flex items-end gap-8">
            <div>
              <div class="text-[11px] uppercase tracking-wider text-muted-foreground">{{ t('macro.available') }}</div>
              <div class="mt-1 text-xl font-semibold tabular-nums">
                {{ formatNumber(availableCount, 0) }}<span class="text-sm font-normal text-muted-foreground">/{{ totalIndicatorCount }}</span>
              </div>
            </div>
            <div>
              <div class="text-[11px] uppercase tracking-wider text-muted-foreground">{{ t('macro.selected') }}</div>
              <div class="mt-1 text-xl font-semibold tabular-nums">{{ formatMacroValue(selectedPoint) }}</div>
            </div>
          </div>
        </section>

        <p v-if="error" class="mt-4 rounded-md bg-destructive/5 px-4 py-3 text-sm text-destructive">
          {{ error }}
        </p>

        <MacroYieldCurve class="mt-8" :points="latest" :loading="loading" />

        <div class="mt-8 grid min-w-0 gap-8 xl:grid-cols-[minmax(0,1.1fr)_minmax(20rem,0.9fr)]">
          <MacroIndicatorTable
            :points="latest"
            :selected-indicator="selectedIndicator"
            :loading="loading"
            @select="selectIndicator"
          />
          <MacroHistoryPanel
            :indicator="selectedIndicator"
            :point="selectedPoint"
            :history="history"
            :loading="historyLoading"
          />
        </div>
      </div>
    </main>
  </div>
</template>
