<script setup lang="ts">
import { onMounted, ref, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { Loader2 } from 'lucide-vue-next'
import { marketApi } from '@/lib/services'
import type { CalendarPoint } from '@/lib/types'
import { splitInstrumentId } from '@/lib/instrument'
import GainLossCalendar from '@/components/GainLossCalendar.vue'
import { Card, CardContent } from '@/components/ui/card'
import { Badge } from '@/components/ui/badge'

const props = defineProps<{
  instrumentId: string
}>()

const emit = defineEmits<{ open: [instrumentId: string] }>()

const { t } = useI18n()
const split = computed(() => splitInstrumentId(props.instrumentId))
const entries = ref<CalendarPoint[]>([])
const currency = ref<string | undefined>(undefined)
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const points = (await marketApi.calendar(props.instrumentId, 365)) ?? []
    entries.value = points
    currency.value = points[0]?.currency
  } catch {
    entries.value = []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-2 py-3">
      <div class="flex items-center gap-2">
        <button class="text-base font-bold hover:underline" @click="emit('open', instrumentId)">
          {{ split.code }}
        </button>
        <Badge v-if="split.type" variant="outline" class="text-[10px]">{{ split.type }}</Badge>
        <span class="text-xs text-muted-foreground">{{ t('market.calendar') }}</span>
      </div>
      <div v-if="loading" class="flex h-[200px] items-center justify-center">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <GainLossCalendar v-else :entries="entries" :currency="currency" />
    </CardContent>
  </Card>
</template>
