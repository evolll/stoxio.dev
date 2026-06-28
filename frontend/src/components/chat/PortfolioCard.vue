<script setup lang="ts">
import {ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {portfolioApi} from '@/lib/services'
import type {DirectiveSnapshot, PortfolioSummary, Position} from '@/lib/types'
import {formatMoney, formatPercent, formatSignedMoney, trendClass} from '@/lib/format'
import {pricedMoney, pricedNumber} from '@/lib/position-pricing'
import {Card, CardContent} from '@/components/ui/card'

const emit = defineEmits<{ openPortfolio: [] }>()

const props = defineProps<{
  snapshot?: DirectiveSnapshot
}>()

const { t } = useI18n()
const summary = ref<PortfolioSummary | null>(null)
const positions = ref<Position[]>([])
const loading = ref(true)

async function load() {
  loading.value = true
  const snap = snapshotRecord(props.snapshot)
  if (snap) {
    summary.value = objectOf<PortfolioSummary>(snap.summary)
    positions.value = arrayOf<Position>(snap.positions)
    loading.value = false
    return
  }
  try {
    const [s, p] = await Promise.all([
      portfolioApi.summary(),
      portfolioApi.positions(),
    ])
    summary.value = s
    positions.value = p ?? []
  } catch {
    // Non-fatal
  } finally {
    loading.value = false
  }
}

function snapshotRecord(snapshot: DirectiveSnapshot | undefined): Record<string, unknown> | null {
  return isRecord(snapshot?.data) ? snapshot.data : null
}

function objectOf<T>(value: unknown): T | null {
  return isRecord(value) ? value as T : null
}

function arrayOf<T>(value: unknown): T[] {
  return Array.isArray(value) ? value.filter(isRecord) as T[] : []
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

watch(() => props.snapshot, load, { immediate: true })
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="p-4">
      <div v-if="loading" class="space-y-3">
        <div class="skeleton h-8 w-32 rounded" />
        <div class="skeleton h-[120px] rounded-xl" />
      </div>
      <template v-else>
        <div class="mb-2 text-base font-semibold text-foreground">Portfolio</div>
        <div class="text-hero text-2xl text-foreground">
          {{ formatMoney(summary?.totalValue) }}
        </div>
        <div class="mt-0.5 flex items-baseline gap-2">
          <span class="text-sm font-semibold tabular-nums" :class="trendClass(summary?.total?.profitLoss)">
            {{ formatSignedMoney(summary?.total?.profitLoss) }}
          </span>
          <span
            v-if="summary?.total?.percent != null"
            class="text-sm tabular-nums"
            :class="trendClass(summary?.total?.percent)"
          >
            {{ formatPercent(summary.total?.percent) }}
          </span>
        </div>
        <!-- Top positions -->
        <div v-if="positions.length" class="mt-3 space-y-1">
          <div
            v-for="pos in positions.slice(0, 4)"
            :key="pos.instrumentId"
            class="row-hover flex items-center justify-between rounded-md p-1.5 text-sm cursor-pointer"
          >
            <span class="font-medium">{{ pos.instrumentId }}</span>
            <div class="flex items-center gap-2">
              <span class="tabular-nums">{{ formatMoney(pricedMoney(pos, pos.marketValue)) }}</span>
              <span class="tabular-nums" :class="trendClass(pricedNumber(pos, pos.total.percent))">
                {{ formatPercent(pricedNumber(pos, pos.total.percent)) }}
              </span>
            </div>
          </div>
        </div>
        <button
          class="mt-3 w-full rounded-lg border border-dashed border-border p-2 text-center text-sm font-medium text-muted-foreground transition-colors hover:border-primary/40 hover:text-primary"
          @click="emit('openPortfolio')"
        >
          {{ t('chat.viewFullPortfolio') }} →
        </button>
      </template>
    </CardContent>
  </Card>
</template>
