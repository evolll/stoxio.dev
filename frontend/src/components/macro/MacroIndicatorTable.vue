<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import type {MacroDataPoint} from '@/lib/types'
import {formatNumber} from '@/lib/format'
import {MACRO_INDICATORS, presentMacroPoint, type MacroDisplayPoint, type MacroIndicatorKey} from '@/lib/macro'
import {Badge} from '@/components/ui/badge'
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table'

const props = defineProps<{
  points: MacroDataPoint[]
  selectedIndicator: MacroIndicatorKey
  loading: boolean
}>()

const emit = defineEmits<{
  select: [indicator: MacroIndicatorKey]
}>()

const {t} = useI18n()
const pointByIndicator = computed(() =>
  new Map(props.points.map((point) => [point.indicator, presentMacroPoint(point)])),
)

function pointFor(indicator: MacroIndicatorKey): MacroDisplayPoint | undefined {
  return pointByIndicator.value.get(indicator)
}

function select(indicator: MacroIndicatorKey) {
  emit('select', indicator)
}
</script>

<template>
  <section class="min-w-0 border border-border/60">
    <div class="flex items-start justify-between gap-3 border-b border-border/60 px-4 py-4">
      <div>
        <h2 class="font-display text-base font-semibold text-foreground">{{ t('macro.indicatorTable') }}</h2>
        <p class="mt-1 text-xs text-muted-foreground">{{ t('macro.indicatorTableSubtitle') }}</p>
      </div>
      <span class="text-xs text-muted-foreground">{{ t('macro.indicatorCount', {count: props.points.length}) }}</span>
    </div>

    <div v-if="props.loading" class="flex min-h-72 items-center justify-center text-sm text-muted-foreground">
      {{ t('common.loading') }}
    </div>

    <Table v-else>
      <TableHeader>
        <TableRow>
          <TableHead>{{ t('macro.indicator') }}</TableHead>
          <TableHead class="text-right">{{ t('macro.value') }}</TableHead>
          <TableHead class="hidden text-right sm:table-cell">{{ t('macro.date') }}</TableHead>
          <TableHead class="text-right">{{ t('macro.status') }}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        <TableRow
          v-for="indicator in MACRO_INDICATORS"
          :key="indicator.key"
          :class="props.selectedIndicator === indicator.key ? 'bg-primary/5' : ''"
          :tabindex="0"
          :aria-selected="props.selectedIndicator === indicator.key"
          @click="select(indicator.key)"
          @keydown.enter="select(indicator.key)"
          @keydown.space.prevent="select(indicator.key)"
        >
          <TableCell>
            <div class="font-medium text-foreground">{{ t(`macro.indicators.${indicator.key}`) }}</div>
            <div class="mt-0.5 text-[11px] text-muted-foreground">{{ indicator.key }}</div>
          </TableCell>
          <TableCell class="text-right tabular-nums">
            <span v-if="pointFor(indicator.key)" class="font-semibold text-foreground">
              {{ formatNumber(pointFor(indicator.key)?.value, 2) }}
              <span v-if="pointFor(indicator.key)?.unit" class="ml-1 text-xs font-normal text-muted-foreground">
                {{ pointFor(indicator.key)?.unit }}
              </span>
            </span>
            <span v-else class="text-muted-foreground">--</span>
          </TableCell>
          <TableCell class="hidden text-right text-xs tabular-nums text-muted-foreground sm:table-cell">
            {{ pointFor(indicator.key)?.date ?? '--' }}
          </TableCell>
          <TableCell class="text-right">
            <Badge v-if="pointFor(indicator.key)" variant="secondary">{{ t('macro.statusAvailable') }}</Badge>
            <Badge v-else variant="outline">{{ t('macro.statusUnavailable') }}</Badge>
          </TableCell>
        </TableRow>
      </TableBody>
    </Table>
  </section>
</template>
