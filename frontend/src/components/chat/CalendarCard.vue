<script setup lang="ts">
import {computed, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {marketApi} from '@/lib/services'
import type {CalendarPoint, DirectiveSnapshot} from '@/lib/types'
import {instrumentTypeKey, splitInstrumentId} from '@/lib/instrument'
import {temporalSnapshot} from '@/lib/directiveSnapshots'
import GainLossCalendar from '@/components/GainLossCalendar.vue'
import {Card, CardContent} from '@/components/ui/card'
import {Badge} from '@/components/ui/badge'

const props = defineProps<{
  instrumentId: string
  snapshot?: DirectiveSnapshot
}>()

const emit = defineEmits<{ open: [instrumentId: string] }>()

const { t } = useI18n()
const split = computed(() => splitInstrumentId(props.instrumentId))
// Accumulate points by date across navigation: paging to an earlier month adds its days without
// dropping months already loaded, so flipping back and forth never loses data.
const entryMap = ref<Map<string, CalendarPoint>>(new Map())
const entries = computed(() => Array.from(entryMap.value.values()))
const currency = ref<string | undefined>(undefined)
const temporal = computed(() => temporalSnapshot(props.snapshot))

function mergePoints(points: CalendarPoint[]) {
  const next = new Map(entryMap.value)
  for (const p of points) {
    next.set(p.date, p)
  }
  entryMap.value = next
}

// GainLossCalendar emits navigate on mount (current month) and on every page/jump, so all fetching
// flows through here as date ranges — no separate initial load.
async function onNavigate({ start, end }: { start: string; end: string }) {
  try {
    const points = (await marketApi.calendar(props.instrumentId, 120, 'day', start, end)) ?? []
    if (!currency.value) {
      currency.value = points[0]?.currency
    }
    mergePoints(points)
  } catch {
    // ignore fetch errors; keep whatever is already loaded
  }
}
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-2 py-3">
      <div class="flex items-center gap-2">
        <button class="text-base font-bold hover:underline" @click="emit('open', instrumentId)">
          {{ split.code }}
        </button>
        <Badge v-if="split.type" variant="outline" class="text-[10px]">
          {{ t(instrumentTypeKey(split.type)) }}
        </Badge>
        <span class="text-xs text-muted-foreground">{{ t('portfolio.calendar') }}</span>
      </div>
      <GainLossCalendar
        :entries="entries"
        :currency="currency"
        :initial-date="temporal?.asOfDate"
        :latest-date="temporal?.asOfDate"
        @navigate="onNavigate"
      />
    </CardContent>
  </Card>
</template>
