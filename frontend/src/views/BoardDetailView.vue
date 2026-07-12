<script setup lang="ts">
// Board detail page — Robinhood-style: hero with latest close + day change, a trend chart built
// from the stored daily series, and the list of member stocks with their live quotes.
import {computed, onMounted, ref, shallowRef, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import {marketApi} from '@/lib/services'
import type {BoardDailyPoint, BoardMember, Candle} from '@/lib/types'
import {formatPercent, trendClass} from '@/lib/format'
import PriceChart from '@/components/PriceChart.vue'
import StockListItem from '@/components/StockListItem.vue'

const props = defineProps<{ boardId: string }>()
const router = useRouter()
const { t } = useI18n()

const daily = ref<BoardDailyPoint[]>([])
const members = ref<BoardMember[]>([])
const loadingDaily = shallowRef(true)
const loadingMembers = shallowRef(true)
let loadToken = 0

// Board name/type are encoded in the canonical id "BOARD_TYPE.slug"; we don't have a name endpoint,
// so the chips that link here pass the name via query, falling back to the slug.
const boardName = computed(() => (router.currentRoute.value.query.name as string) || boardSlug.value)
const boardSlug = computed(() => props.boardId.split('.').slice(1).join('.') || props.boardId)

const latest = computed(() => (daily.value.length ? daily.value[daily.value.length - 1] : null))

// Map the daily series to candle-like rows so PriceChart can draw it as an area series.
const chartCandles = computed<Candle[]>(() =>
  daily.value.map((p) => ({
    date: p.date,
    barAt: `${p.date}T00:00:00Z`,
    period: 'DAILY',
    open: p.closeValue.amount,
    high: p.closeValue.amount,
    low: p.closeValue.amount,
    close: p.closeValue.amount,
    volume: 0,
    currency: p.closeValue.currency,
  })),
)

function load() {
  const token = ++loadToken
  daily.value = []
  members.value = []
  void loadDaily(token)
  void loadMembers(token)
}

async function loadDaily(token: number) {
  loadingDaily.value = true
  const result = await marketApi.boardDaily(props.boardId, 180).catch(() => [])
  if (token === loadToken) {
    daily.value = result ?? []
    loadingDaily.value = false
  }
}

async function loadMembers(token: number) {
  loadingMembers.value = true
  const result = await marketApi.boardMembers(props.boardId).catch(() => [])
  if (token === loadToken) {
    members.value = result ?? []
    loadingMembers.value = false
  }
}

function openSymbol(instrumentId: string) {
  router.push({ name: 'instrument', params: { instrumentId } })
}

watch(() => props.boardId, load)
onMounted(load)
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div v-if="loadingDaily && loadingMembers" class="space-y-6">
        <div class="mx-auto h-10 w-48 skeleton rounded" />
        <div class="skeleton h-[320px] rounded-xl" />
      </div>

      <template v-else>
        <!-- Hero -->
        <div class="mb-8 text-center">
          <h1 class="font-display text-3xl font-bold tracking-tight text-foreground">{{ boardName }}</h1>
          <p class="mt-1 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
            {{ t('board.section') }}
          </p>
          <div v-if="latest" class="mt-4 flex items-baseline justify-center gap-3">
            <span class="text-hero text-5xl text-foreground tabular-nums">{{ latest.closeValue.amount.toFixed(2) }}</span>
            <span class="text-xl font-semibold tabular-nums" :class="trendClass(latest.changePercent)">
              {{ formatPercent(latest.changePercent) }}
            </span>
          </div>
        </div>

        <!-- Trend chart -->
        <div v-if="chartCandles.length" class="mb-8">
          <PriceChart :candles="chartCandles" :height="360" />
        </div>
        <div v-else-if="loadingDaily" class="mb-8 skeleton h-[360px] rounded-xl" />
        <p v-else class="mb-8 py-8 text-center text-sm text-muted-foreground">{{ t('board.noTrend') }}</p>

        <!-- Member stocks -->
        <div v-if="members.length">
          <div class="mb-2">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t('board.members') }}
            </span>
          </div>
          <StockListItem
            v-for="m in members"
            :key="m.instrumentId"
            :instrument-id="m.instrumentId"
            :name="m.name ?? undefined"
            :price="m.last"
            :change-percent="m.changePercent"
            @click="openSymbol(m.instrumentId)"
          />
        </div>
        <div v-else-if="loadingMembers" class="space-y-2">
          <div v-for="i in 6" :key="i" class="skeleton h-14 rounded-lg" />
        </div>
        <p v-else class="py-8 text-center text-sm text-muted-foreground">{{ t('board.noMembers') }}</p>
      </template>
    </main>
  </div>
</template>
