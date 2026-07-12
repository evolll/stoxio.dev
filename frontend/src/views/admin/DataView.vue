<script setup lang="ts">
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {adminApi} from '@/lib/services'
import type {DataInstrumentVo, DataQuoteVo, DataNewsVo, DataMacroVo, Page} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Button} from '@/components/ui/button'
import {ChevronLeft, ChevronRight, Loader2} from 'lucide-vue-next'
import {instrumentRegionKey, instrumentTypeKey} from '@/lib/instrument'

const { t } = useI18n()
const PAGE_SIZE = 25

type Tab = 'instruments' | 'quotes' | 'news' | 'macro'
const tabs: { key: Tab; labelKey: string }[] = [
  { key: 'instruments', labelKey: 'admin.dataInstruments' },
  { key: 'quotes', labelKey: 'admin.dataQuotes' },
  { key: 'news', labelKey: 'admin.dataNews' },
  { key: 'macro', labelKey: 'admin.dataMacro' },
]
const activeTab = ref<Tab>('instruments')

const instruments = ref<DataInstrumentVo[]>([])
const quotes = ref<DataQuoteVo[]>([])
const news = ref<DataNewsVo[]>([])
const macroData = ref<DataMacroVo[]>([])
const loading = ref(false)
const error = ref('')
const page = ref(0)
const total = ref(0)
const totalPages = ref(0)

function items(): unknown[] {
  switch (activeTab.value) {
    case 'instruments':
      return instruments.value
    case 'quotes':
      return quotes.value
    case 'news':
      return news.value
    case 'macro':
      return macroData.value
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const tab = activeTab.value
    let result: Page<unknown> | undefined
    switch (tab) {
      case 'instruments':
        result = (await adminApi.dataInstruments(page.value, PAGE_SIZE)) as unknown as Page<unknown>
        instruments.value = (result?.content as DataInstrumentVo[]) ?? []
        break
      case 'quotes':
        result = (await adminApi.dataQuotes(page.value, PAGE_SIZE)) as unknown as Page<unknown>
        quotes.value = (result?.content as DataQuoteVo[]) ?? []
        break
      case 'news':
        result = (await adminApi.dataNews(page.value, PAGE_SIZE)) as unknown as Page<unknown>
        news.value = (result?.content as DataNewsVo[]) ?? []
        break
      case 'macro':
        result = (await adminApi.dataMacro(page.value, PAGE_SIZE)) as unknown as Page<unknown>
        macroData.value = (result?.content as DataMacroVo[]) ?? []
        break
    }
    total.value = result?.total ?? 0
    totalPages.value = result?.totalPages ?? 0
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

function switchTab(tab: Tab) {
  activeTab.value = tab
  page.value = 0
  load()
}

onMounted(load)
</script>

<template>
  <div>
    <!-- Tab bar -->
    <div class="mb-4 flex gap-1 overflow-x-auto border-b border-border/60">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        type="button"
        class="shrink-0 border-b-2 px-3 py-2 text-sm font-medium transition-colors"
        :class="activeTab === tab.key ? 'border-primary text-foreground' : 'border-transparent text-muted-foreground hover:text-foreground'"
        @click="switchTab(tab.key)"
      >
        {{ t(tab.labelKey) }}
      </button>
    </div>

    <p v-if="error" class="mb-4 text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <!-- Instruments tab -->
    <div v-if="activeTab === 'instruments' && !loading" class="space-y-2">
      <div v-for="item in instruments" :key="item.code" class="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-lg border-b border-border/20 px-3 py-2.5 last:border-b-0 sm:px-4">
        <code class="text-sm font-medium">{{ item.code }}</code>
        <span class="text-sm">{{ item.name }}</span>
        <Badge variant="secondary" class="text-[10px]">{{ t(instrumentTypeKey(item.type)) }}</Badge>
        <Badge variant="outline" class="text-[10px]">{{ t(instrumentRegionKey(item.region)) }}</Badge>
        <Badge v-if="item.watched" variant="secondary" class="ml-auto text-[10px]">watched</Badge>
      </div>
    </div>

    <!-- Quotes tab -->
    <div v-if="activeTab === 'quotes' && !loading" class="space-y-2">
      <div v-for="item in quotes" :key="`${item.code}-${item.tradeDate}`" class="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-lg border-b border-border/20 px-3 py-2.5 last:border-b-0 sm:px-4">
        <code class="text-sm font-medium">{{ item.code }}</code>
        <span class="text-sm tabular-nums">{{ item.last }}</span>
        <span class="text-xs tabular-nums" :class="item.changePercent >= 0 ? 'text-green-600' : 'text-red-600'">{{ item.changePercent >= 0 ? '+' : '' }}{{ item.changePercent }}%</span>
        <Badge variant="outline" class="ml-auto text-[10px]">{{ item.tradeDate }}</Badge>
      </div>
    </div>

    <!-- News tab -->
    <div v-if="activeTab === 'news' && !loading" class="space-y-2">
      <div v-for="item in news" :key="item.title" class="rounded-lg px-4 py-2.5 border-b border-border/20 last:border-b-0">
        <div class="flex min-w-0 items-center gap-2">
          <span class="text-sm font-medium truncate">{{ item.title }}</span>
          <Badge variant="secondary" class="shrink-0 text-[10px]">{{ item.category }}</Badge>
        </div>
        <p class="mt-1 text-xs text-muted-foreground">{{ item.source }} · {{ new Date(item.publishedAt).toLocaleString() }}</p>
      </div>
    </div>

    <!-- Macro tab -->
    <div v-if="activeTab === 'macro' && !loading" class="space-y-2">
      <div v-for="item in macroData" :key="`${item.indicator}-${item.dataDate}`" class="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-lg border-b border-border/20 px-3 py-2.5 last:border-b-0 sm:px-4">
        <code class="text-sm font-medium">{{ item.indicator }}</code>
        <span class="text-sm tabular-nums">{{ item.value }}</span>
        <Badge variant="outline" class="text-[10px]">{{ t(instrumentRegionKey(item.region)) }}</Badge>
        <span class="ml-auto text-xs text-muted-foreground">{{ item.dataDate }}</span>
      </div>
    </div>

    <!-- Pagination -->
    <div v-if="total > PAGE_SIZE" class="mt-3 flex items-center justify-between">
      <span class="text-xs text-muted-foreground">
        {{ page * PAGE_SIZE + 1 }}-{{ Math.min((page + 1) * PAGE_SIZE, total) }} / {{ total }}
      </span>
      <div class="flex gap-1">
        <Button size="icon-sm" variant="outline" :disabled="page <= 0" @click="page--; load()">
          <ChevronLeft class="size-3.5" />
        </Button>
        <Button size="icon-sm" variant="outline" :disabled="page >= totalPages - 1" @click="page++; load()">
          <ChevronRight class="size-3.5" />
        </Button>
      </div>
    </div>

    <p v-if="!items().length && !loading" class="py-8 text-center text-muted-foreground">--</p>
  </div>
</template>
