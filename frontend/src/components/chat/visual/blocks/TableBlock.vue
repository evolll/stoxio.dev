<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {formatVisualValue} from '@/lib/visuals/formats'
import type {VisualDataValue, VisualTableColumn, VisualTableNode} from '@/lib/visuals/types'

const props = defineProps<{
  node: VisualTableNode
}>()

const {locale} = useI18n()
const columnMaximums = computed(() => new Map(props.node.columns.map((column) => {
  const values = props.node.rows
    .map((row) => row.values[column.key])
    .filter((value): value is number => typeof value === 'number')
  return [column.key, Math.max(...values.map(Math.abs), 0)]
})))

function displayValue(column: VisualTableColumn, value: VisualDataValue | undefined): string {
  if (value === undefined) {
    return '—'
  }
  return formatVisualValue(value, column.format ?? defaultFormat(column), locale.value)
}

function defaultFormat(column: VisualTableColumn) {
  if (column.type === 'percent') {
    return 'percent-1' as const
  }
  if (column.type === 'currency') {
    return 'currency-cny' as const
  }
  if (column.type === 'number' || column.type === 'bar') {
    return 'number-1' as const
  }
  return undefined
}

function numericColumn(column: VisualTableColumn): boolean {
  return column.type === 'number' || column.type === 'percent' || column.type === 'currency' || column.type === 'bar'
}

function barWidth(column: VisualTableColumn, value: VisualDataValue | undefined): string {
  const maximum = columnMaximums.value.get(column.key) ?? 0
  return typeof value === 'number' && maximum > 0 ? `${Math.abs(value) / maximum * 100}%` : '0%'
}

function rowClass(row: VisualTableNode['rows'][number]): string {
  return row.emphasis === 'strong' ? 'font-medium text-primary' : ''
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div data-visual-table class="min-w-0 overflow-x-auto rounded-lg border border-border/70">
      <table
        class="w-full min-w-full border-collapse text-[0.8rem] text-foreground"
        :class="{'min-w-[42rem]': node.columns.length > 5}"
      >
        <thead>
          <tr>
            <th
              v-for="column in node.columns"
              :key="column.key"
              class="border-b border-border/75 bg-muted/45 px-2.5 py-2.5 text-left align-middle text-xs font-medium text-muted-foreground max-[520px]:px-1.5 max-[520px]:py-2"
              :class="{'text-right tabular-nums': numericColumn(column)}"
            >{{ column.label }}</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in node.rows"
            :key="row.id"
            class="last:[&>td]:border-b-0 hover:[&>td]:bg-muted"
            :class="rowClass(row)"
          >
            <td
              v-for="column in node.columns"
              :key="column.key"
              class="border-b border-border/75 px-2.5 py-2.5 text-left align-middle transition-colors max-[520px]:px-1.5 max-[520px]:py-2 motion-reduce:transition-none"
              :class="{'text-right tabular-nums': numericColumn(column)}"
            >
              <div v-if="column.type === 'bar'" class="relative min-w-28 overflow-hidden rounded-md bg-muted/70 px-1.5 py-1 max-[520px]:min-w-14">
                <i
                  class="absolute inset-y-0 left-0 rounded-[inherit] bg-chart-2/20"
                  :style="{width: barWidth(column, row.values[column.key])}"
                  aria-hidden="true"
                />
                <span class="relative z-10">{{ displayValue(column, row.values[column.key]) }}</span>
              </div>
              <template v-else>{{ displayValue(column, row.values[column.key]) }}</template>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
