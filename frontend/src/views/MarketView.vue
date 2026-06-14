<script setup lang="ts">
// Search instruments, show quotes, and a small movers list.
import { onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { Search, Loader2, Plus } from 'lucide-vue-next'
import { marketApi, portfolioApi } from '@/lib/services'
import type { Quote, Instrument, WatchlistItem } from '@/lib/types'
import { formatMoney, formatPercent, trendClass } from '@/lib/format'
import { usePrefsStore } from '@/stores/prefs'
import { useInfiniteScroll } from '@/lib/useInfiniteScroll'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table'

const router = useRouter()
const { t } = useI18n()
const prefs = usePrefsStore()

const keyword = ref('')
const results = ref<Instrument[]>([])
const searching = ref(false)
const error = ref('')
const hasMore = ref(false)
const sentinel = ref<HTMLElement | null>(null)
const PAGE_SIZE = 30
let offset = 0

const movers = ref<Quote[]>([])

let debounce: ReturnType<typeof setTimeout> | undefined

async function fetchPage() {
  const kw = keyword.value.trim()
  if (!kw) {
    return
  }
  searching.value = true
  error.value = ''
  try {
    const page = (await marketApi.search(kw, { offset, limit: PAGE_SIZE })) ?? []
    results.value = offset === 0 ? page : [...results.value, ...page]
    offset += page.length
    hasMore.value = page.length === PAGE_SIZE
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('market.searchFailed')
    hasMore.value = false
  } finally {
    searching.value = false
  }
}

function resetAndSearch() {
  const kw = keyword.value.trim()
  results.value = []
  offset = 0
  hasMore.value = false
  if (kw) {
    fetchPage()
  }
}

watch(keyword, () => {
  if (debounce) clearTimeout(debounce)
  debounce = setTimeout(resetAndSearch, 300)
})

useInfiniteScroll({
  sentinel,
  hasMore,
  onLoadMore: fetchPage,
})

async function loadMovers() {
  // Movers are derived from the watchlist quotes as a lightweight stand-in.
  try {
    const items: WatchlistItem[] = (await portfolioApi.watchlist()) ?? []
    const quotes = await Promise.all(
      items.map((item) => marketApi.quote(item.instrumentId, prefs.displayCurrency).catch(() => null)),
    )
    movers.value = quotes
      .filter((q): q is Quote => q !== null)
      .sort((a, b) => Math.abs(b.changePercent) - Math.abs(a.changePercent))
  } catch {
    movers.value = []
  }
}

function open(instrumentId: string) {
  router.push({ name: 'instrument', params: { instrumentId } })
}

async function addWatch(instrumentId: string) {
  try {
    await portfolioApi.addWatch(instrumentId)
    await loadMovers()
  } catch {
    // Non-fatal in this view.
  }
}

onMounted(loadMovers)
</script>

<template>
  <div class="space-y-6">
    <h1 class="text-2xl font-semibold tracking-tight">{{ t('market.title') }}</h1>

    <form class="flex gap-2" @submit.prevent="resetAndSearch">
      <div class="relative flex-1">
        <Search class="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          v-model="keyword"
          class="pl-9"
          :placeholder="t('market.searchPlaceholder')"
        />
        <Loader2 v-if="searching" class="absolute right-3 top-1/2 size-4 -translate-y-1/2 animate-spin text-muted-foreground" />
      </div>
      <Button type="submit" :disabled="searching || !keyword.trim()">
        <Search v-if="!searching" class="size-4" />
        {{ t('common.search') }}
      </Button>
    </form>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div class="grid gap-6 lg:grid-cols-3">
      <!-- Results -->
      <Card class="lg:col-span-2">
        <CardHeader>
          <CardTitle class="text-base">{{ t('market.results') }}</CardTitle>
        </CardHeader>
        <CardContent class="px-0">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{{ t('market.table.symbol') }}</TableHead>
                <TableHead>{{ t('market.table.name') }}</TableHead>
                <TableHead>{{ t('market.table.type') }}</TableHead>
                <TableHead class="text-right">{{ t('market.table.action') }}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              <TableRow v-for="r in results" :key="r.id" class="cursor-pointer" @click="open(r.id)">
                <TableCell class="font-medium">{{ r.code }}</TableCell>
                <TableCell class="text-muted-foreground">{{ r.name }}</TableCell>
                <TableCell><Badge variant="secondary">{{ r.type }}</Badge></TableCell>
                <TableCell class="text-right">
                  <Button variant="ghost" size="icon-sm" @click.stop="addWatch(r.id)">
                    <Plus class="size-4" />
                  </Button>
                </TableCell>
              </TableRow>
              <TableRow v-if="!results.length && !searching">
                <TableCell colspan="4" class="py-8 text-center text-muted-foreground">
                  {{ keyword ? t('market.noMatches') : t('market.startTyping') }}
                </TableCell>
              </TableRow>
              <!-- Infinite-scroll sentinel row: loads the next page when it scrolls into view. -->
              <TableRow v-if="hasMore">
                <TableCell colspan="4" class="py-3 text-center">
                  <div ref="sentinel" class="flex justify-center">
                    <Loader2 v-if="searching" class="size-4 animate-spin text-muted-foreground" />
                  </div>
                </TableCell>
              </TableRow>
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <!-- Movers -->
      <Card>
        <CardHeader>
          <CardTitle class="text-base">{{ t('market.movers') }}</CardTitle>
        </CardHeader>
        <CardContent class="space-y-1">
          <button
            v-for="m in movers"
            :key="m.instrumentId"
            class="flex w-full items-center justify-between rounded-md px-2 py-2 text-left hover:bg-accent"
            @click="open(m.instrumentId)"
          >
            <div>
              <div class="font-medium">{{ m.instrumentId }}</div>
              <div class="text-sm text-muted-foreground">{{ m.name }}</div>
            </div>
            <div class="text-right">
              <div class="tabular-nums">{{ formatMoney(m.last) }}</div>
              <div class="text-sm tabular-nums" :class="trendClass(m.changePercent)">
                {{ formatPercent(m.changePercent) }}
              </div>
            </div>
          </button>
          <p v-if="!movers.length" class="py-6 text-center text-sm text-muted-foreground">
            {{ t('market.noMovers') }}
          </p>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
