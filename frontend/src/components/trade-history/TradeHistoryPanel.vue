<script setup lang="ts">
import {computed, onMounted, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import TradeHistoryList from '@/components/trade-history/TradeHistoryList.vue'
import {Button} from '@/components/ui/button'
import {portfolioApi} from '@/lib/services'
import type {TradeView} from '@/lib/types'

const props = withDefaults(defineProps<{
  instrumentId?: string
  title?: string
  previewLimit?: number
  refreshKey?: number
}>(), {
  previewLimit: 4,
  refreshKey: 0,
})

const { t } = useI18n()
const router = useRouter()

const previewTrades = ref<TradeView[]>([])
const loadingPreview = ref(false)
const loadFailed = ref(false)

const panelTitle = computed(() => props.title ?? t('tradeHistory.title'))
const emptyText = computed(() => props.instrumentId ? t('tradeHistory.emptyForInstrument') : t('tradeHistory.empty'))
const showInstrument = computed(() => !props.instrumentId)
const canViewAll = computed(() => previewTrades.value.length > 0)

async function loadPreview() {
  loadingPreview.value = true
  loadFailed.value = false
  try {
    const result = await portfolioApi.trades({
      instrumentId: props.instrumentId,
      page: 0,
      size: props.previewLimit,
    })
    previewTrades.value = result.content
  } catch {
    previewTrades.value = []
    loadFailed.value = true
  } finally {
    loadingPreview.value = false
  }
}

function openAll() {
  const query = props.instrumentId ? { instrumentId: props.instrumentId } : undefined
  router.push({ name: 'portfolio-trades', query })
}

watch(() => [props.instrumentId, props.refreshKey] as const, () => {
  loadPreview()
})
onMounted(loadPreview)
</script>

<template>
  <section>
    <div class="mb-2 flex items-center justify-between gap-3">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ panelTitle }}
      </span>
      <span v-if="previewTrades.length" class="text-[11px] tabular-nums text-muted-foreground">
        {{ t('tradeHistory.recentCount', { count: previewTrades.length }) }}
      </span>
    </div>

    <TradeHistoryList
      :trades="previewTrades"
      :loading="loadingPreview"
      :empty-text="loadFailed ? t('tradeHistory.loadFailed') : emptyText"
      :show-instrument="showInstrument"
    />

    <div class="mt-3 flex justify-end">
      <Button variant="outline" size="sm" :disabled="!canViewAll" @click="openAll">
        {{ t('tradeHistory.viewAll') }}
      </Button>
    </div>

  </section>
</template>
