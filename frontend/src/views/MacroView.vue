<script setup lang="ts">
import {computed, ref, shallowRef, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Globe2, Landmark, RefreshCw} from 'lucide-vue-next'
import {macroApi} from '@/lib/services'
import type {MacroDataPoint} from '@/lib/types'
import {formatNumber} from '@/lib/format'
import {
  MACRO_INDICATORS,
  MACRO_REGIONS,
  type MacroIndicatorKey,
  type MacroRegion,
} from '@/lib/macro'
import {Button} from '@/components/ui/button'
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip'
import MacroHistoryPanel from '@/components/macro/MacroHistoryPanel.vue'
import MacroIndicatorTable from '@/components/macro/MacroIndicatorTable.vue'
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

function refresh() {
  void loadRegion()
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
        <header class="mb-6 flex items-start justify-between gap-4">
          <div>
            <div class="mb-2 flex items-center gap-2 text-[11px] font-semibold uppercase tracking-[0.18em] text-primary">
              <Landmark class="size-4" />
              {{ t('macro.eyebrow') }}
            </div>
            <h1 class="font-display text-2xl font-bold text-foreground sm:text-3xl">{{ t('macro.title') }}</h1>
            <p class="mt-2 max-w-2xl text-sm text-muted-foreground">{{ t('macro.subtitle') }}</p>
          </div>
          <Tooltip>
            <TooltipTrigger as-child>
              <Button variant="ghost" size="icon-sm" :disabled="loading" @click="refresh">
                <RefreshCw class="size-4" :class="loading ? 'animate-spin' : ''" />
                <span class="sr-only">{{ t('common.refresh') }}</span>
              </Button>
            </TooltipTrigger>
            <TooltipContent>{{ t('common.refresh') }}</TooltipContent>
          </Tooltip>
        </header>

        <div class="grid gap-6 lg:grid-cols-[13rem_minmax(0,1fr)]">
          <aside class="border-b border-border/60 pb-5 lg:border-b-0 lg:border-r lg:pb-0 lg:pr-5">
            <div class="mb-3 flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              <Globe2 class="size-4" />
              {{ t('macro.regionSelect') }}
            </div>
            <div class="grid grid-cols-2 gap-2 lg:grid-cols-1">
              <button
                v-for="region in MACRO_REGIONS"
                :key="region.key"
                type="button"
                class="flex items-center justify-between border px-3 py-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                :class="selectedRegion === region.key
                  ? 'border-primary bg-primary/5 text-foreground'
                  : 'border-border/60 text-muted-foreground hover:border-border hover:text-foreground'"
                @click="selectRegion(region.key)"
              >
                <span>
                  <span class="block text-sm font-semibold">{{ t(`macro.regions.${region.key}`) }}</span>
                  <span class="mt-1 block text-[11px] uppercase tracking-wider text-muted-foreground">{{ region.code }}</span>
                </span>
                <span
                  class="size-2 rounded-full"
                  :class="selectedRegion === region.key ? 'bg-primary' : 'bg-border'"
                  aria-hidden="true"
                />
              </button>
            </div>

            <div class="mt-6 border-t border-border/60 pt-4">
              <div class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('macro.sourceChain') }}</div>
              <p class="mt-2 text-xs leading-5 text-foreground">{{ t(`macro.sources.${selectedRegion}`) }}</p>
              <p class="mt-2 text-[11px] leading-5 text-muted-foreground">{{ t('macro.sourceNote') }}</p>
            </div>
          </aside>

          <div class="min-w-0 space-y-6">
            <section class="flex flex-wrap items-end justify-between gap-4 border-b border-border/60 pb-5">
              <div>
                <div class="flex items-center gap-2">
                  <h2 class="font-display text-xl font-semibold">{{ selectedRegionName }}</h2>
                  <span class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">{{ selectedRegion }}</span>
                </div>
                <div class="mt-2 text-xs text-muted-foreground">
                  {{ latestDate ? t('macro.latestDate', {date: latestDate}) : t('macro.noLatestDate') }}
                </div>
              </div>
              <div class="flex items-end gap-6">
                <div>
                  <div class="text-[11px] uppercase tracking-wider text-muted-foreground">{{ t('macro.available') }}</div>
                  <div class="mt-1 text-xl font-semibold tabular-nums">{{ formatNumber(availableCount, 0) }}<span class="text-sm font-normal text-muted-foreground">/{{ totalIndicatorCount }}</span></div>
                </div>
                <div>
                  <div class="text-[11px] uppercase tracking-wider text-muted-foreground">{{ t('macro.selected') }}</div>
                  <div class="mt-1 text-xl font-semibold tabular-nums">{{ selectedPoint ? formatNumber(selectedPoint.value, 2) : '--' }}</div>
                </div>
              </div>
            </section>

            <p v-if="error" class="border border-destructive/30 bg-destructive/5 px-4 py-3 text-sm text-destructive">
              {{ error }}
            </p>

            <MacroYieldCurve :points="latest" :loading="loading" />

            <div class="grid min-w-0 gap-6 xl:grid-cols-[minmax(0,1.2fr)_minmax(20rem,0.8fr)]">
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
        </div>
      </div>
    </main>
  </div>
</template>
