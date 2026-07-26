<script setup lang="ts">
import {ArrowDown, ArrowUp, ArrowUpDown} from 'lucide-vue-next'
import {computed, shallowRef} from 'vue'
import {useI18n} from 'vue-i18n'
import {formatVisualValue} from '@/lib/visuals/formats'
import type {VisualDataValue, VisualTableCell, VisualTableColumn, VisualTableNode, VisualTableRow, VisualTableValue, VisualTone} from '@/lib/visuals/types'
import TableSparkline from './TableSparkline.vue'

const props = defineProps<{
  node: VisualTableNode
}>()

const {locale, t} = useI18n()
const sortKey = shallowRef<string | null>(null)
const sortDirection = shallowRef<'asc' | 'desc'>('asc')

interface TableColumnGroup {
  key: string
  label: string
  columns: VisualTableColumn[]
  standalone: boolean
}

const hasColumnGroups = computed(() => props.node.columns.some((column) => Boolean(column.group)))
const columnGroups = computed<TableColumnGroup[]>(() => {
  const groups: TableColumnGroup[] = []
  for (const column of props.node.columns) {
    const groupLabel = column.group ?? column.label
    const standalone = column.group === undefined
    const previous = groups[groups.length - 1]
    if (!previous || previous.label !== groupLabel || previous.standalone !== standalone) {
      groups.push({
        key: column.group ?? `column:${column.key}`,
        label: groupLabel,
        columns: [column],
        standalone,
      })
    } else {
      previous.columns.push(column)
    }
  }
  return groups
})

const sortedRows = computed(() => {
  const decoratedRows = props.node.rows.map((row, index) => ({row, index}))
  const column = props.node.columns.find((item) => item.key === sortKey.value)
  if (!column) {
    return decoratedRows
  }
  const dataRows = decoratedRows.filter((item) => item.row.kind === 'data').sort((left, right) => {
    const comparison = compareValues(left.row.values[column.key], right.row.values[column.key], column)
    return sortDirection.value === 'asc' ? comparison : -comparison
  })
  let dataIndex = 0
  return decoratedRows.map((item) => item.row.kind === 'data' ? dataRows[dataIndex++]! : item)
})

const columnMaximums = computed(() => new Map(props.node.columns.map((column) => {
  const values = props.node.rows
    .map((row) => row.values[column.key])
    .map((value) => cellValue(value))
    .filter((value): value is number => typeof value === 'number')
  return [column.key, Math.max(...values.map(Math.abs), 0)]
})))
const columnMinimums = computed(() => new Map(props.node.columns.map((column) => {
  const values = props.node.rows
    .map((row) => row.values[column.key])
    .map((value) => cellValue(value))
    .filter((value): value is number => typeof value === 'number')
  return [column.key, Math.min(...values, 0)]
})))

function displayValue(column: VisualTableColumn, value: VisualTableValue | undefined): string {
  if (value === undefined) {
    return '—'
  }
  const normalized = cellValue(value)
  if (normalized === undefined || Array.isArray(normalized)) {
    return '—'
  }
  return formatVisualValue(normalized, column.format ?? defaultFormat(column), locale.value, column.currency)
}

function cellValue(value: VisualTableValue | undefined): VisualDataValue | number[] | undefined {
  if (value === undefined) {
    return undefined
  }
  if (Array.isArray(value)) {
    return value
  }
  return isTableCell(value) ? value.value : value
}

function cellDetail(value: VisualTableValue | undefined): string | undefined {
  return value !== undefined && !Array.isArray(value) && isTableCell(value) ? value.detail : undefined
}

function cellState(value: VisualTableValue | undefined): VisualTableCell['state'] {
  return value !== undefined && !Array.isArray(value) && isTableCell(value) ? value.state : undefined
}

function cellTone(value: VisualTableValue | undefined, fallback: VisualTone): VisualTone {
  return value !== undefined && !Array.isArray(value) && isTableCell(value) ? value.tone ?? fallback : fallback
}

function isTableCell(value: VisualTableValue): value is VisualTableCell {
  return typeof value === 'object' && !Array.isArray(value) && 'value' in value
}

function defaultFormat(column: VisualTableColumn) {
  if (column.type === 'percent') {
    return 'percent' as const
  }
  if (column.type === 'currency') {
    return 'currency' as const
  }
  if (column.type === 'number' || column.type === 'bar') {
    return 'number' as const
  }
  if (column.type === 'delta' || column.type === 'rank' || column.type === 'heatmap') {
    return 'number' as const
  }
  return undefined
}

function numericColumn(column: VisualTableColumn): boolean {
  return column.type === 'number' || column.type === 'percent' || column.type === 'currency' || column.type === 'bar'
    || column.type === 'heatmap' || column.type === 'delta' || column.type === 'rank'
}

function barWidth(column: VisualTableColumn, value: VisualTableValue | undefined): string {
  const maximum = columnMaximums.value.get(column.key) ?? 0
  const normalized = cellValue(value)
  return typeof normalized === 'number' && maximum > 0 ? `${Math.abs(normalized) / maximum * 100}%` : '0%'
}

function rowClass(row: VisualTableRow): string {
  const toneClass: Record<VisualTone, string> = {
    neutral: '',
    primary: 'bg-primary/5',
    info: 'bg-chart-2/5',
    success: 'bg-chart-3/5',
    warning: 'bg-chart-4/5',
    danger: 'bg-destructive/5',
  }
  const kindClass: Record<VisualTableRow['kind'], string> = {
    data: '',
    subtotal: '[&>td]:border-t [&>td]:border-border/80 font-medium',
    total: '[&>td]:border-t-2 [&>td]:border-border font-semibold text-foreground',
  }
  return `${row.emphasis === 'strong' ? 'font-medium text-primary' : ''} ${toneClass[row.tone]} ${kindClass[row.kind]}`
}

function firstColumnClass(index: number, header: boolean): string {
  if (index !== 0) {
    return ''
  }
  return header
    ? 'sticky left-0 z-30 bg-muted/95 backdrop-blur-sm'
    : 'sticky left-0 z-[5] bg-background/95 backdrop-blur-sm'
}

function columnHeaderClass(index: number): string {
  return firstColumnClass(index, true)
}

function isSparkline(value: VisualTableValue | undefined): value is number[] {
  return Array.isArray(value)
}

function sparklineValues(value: VisualTableValue | undefined): number[] {
  return isSparkline(value) ? value : []
}

function isPositiveDelta(value: VisualTableValue | undefined): boolean {
  const normalized = cellValue(value)
  return typeof normalized === 'number' && normalized > 0
}

function heatmapClass(column: VisualTableColumn, value: VisualTableValue | undefined): string {
  const normalized = cellValue(value)
  if (typeof normalized !== 'number') {
    return 'bg-muted/30'
  }
  const minimum = columnMinimums.value.get(column.key) ?? 0
  const maximum = columnMaximums.value.get(column.key) ?? 0
  const span = Math.max(maximum - minimum, 1)
  const level = (normalized - minimum) / span
  if (level >= 0.75) {
    return 'bg-chart-2/35'
  }
  if (level >= 0.5) {
    return 'bg-chart-2/25'
  }
  if (level >= 0.25) {
    return 'bg-chart-2/15'
  }
  return 'bg-muted/40'
}

function deltaClass(value: VisualTableValue | undefined): string {
  const normalized = cellValue(value)
  if (typeof normalized !== 'number') {
    return 'text-muted-foreground'
  }
  return normalized > 0 ? 'text-chart-3' : normalized < 0 ? 'text-destructive' : 'text-muted-foreground'
}

function compareValues(left: VisualTableValue | undefined, right: VisualTableValue | undefined, column: VisualTableColumn): number {
  const leftValue = sortableValue(left)
  const rightValue = sortableValue(right)
  if (leftValue === null && rightValue === null) {
    return 0
  }
  if (leftValue === null) {
    return 1
  }
  if (rightValue === null) {
    return -1
  }
  if (typeof leftValue === 'number' && typeof rightValue === 'number') {
    return leftValue - rightValue
  }
  return String(leftValue).localeCompare(String(rightValue), locale.value, {
    numeric: column.type !== 'status',
    sensitivity: 'base',
  })
}

function sortableValue(value: VisualTableValue | undefined): string | number | null {
  const normalized = cellValue(value)
  return Array.isArray(normalized) || normalized === undefined ? null : normalized
}

function toggleSort(column: VisualTableColumn): void {
  if (sortKey.value === column.key) {
    sortDirection.value = sortDirection.value === 'asc' ? 'desc' : 'asc'
    return
  }
  sortKey.value = column.key
  sortDirection.value = 'asc'
}

function sortIcon(column: VisualTableColumn) {
  if (sortKey.value !== column.key) {
    return ArrowUpDown
  }
  return sortDirection.value === 'asc' ? ArrowUp : ArrowDown
}

function sortState(column: VisualTableColumn): 'ascending' | 'descending' | 'none' {
  if (sortKey.value !== column.key) {
    return 'none'
  }
  return sortDirection.value === 'asc' ? 'ascending' : 'descending'
}

function sortLabel(column: VisualTableColumn): string {
  const state = sortState(column)
  if (state === 'ascending') {
    return `${t('chat.tableSort', {label: column.label})} (${t('chat.tableSortAscending')})`
  }
  if (state === 'descending') {
    return `${t('chat.tableSort', {label: column.label})} (${t('chat.tableSortDescending')})`
  }
  return t('chat.tableSort', {label: column.label})
}

function statusClass(row: VisualTableRow, value?: VisualTableValue): string {
  const toneClass: Record<VisualTone, string> = {
    neutral: 'bg-muted text-muted-foreground',
    primary: 'bg-primary/12 text-primary',
    info: 'bg-chart-2/12 text-chart-2',
    success: 'bg-chart-3/12 text-chart-3',
    warning: 'bg-chart-4/12 text-chart-4',
    danger: 'bg-destructive/12 text-destructive',
  }
  return toneClass[cellTone(value, row.tone)]
}

function stateClass(value: VisualTableValue | undefined): string {
  const state = cellState(value)
  if (state === 'hit') {
    return 'border-l-2 border-chart-3/70 bg-chart-3/8'
  }
  if (state === 'open') {
    return 'border-l-2 border-chart-4/70 bg-chart-4/8'
  }
  if (state === 'rejected') {
    return 'border-l-2 border-destructive/70 bg-destructive/8'
  }
  if (state === 'empty') {
    return 'border-l-2 border-border/70 bg-muted/35 text-muted-foreground'
  }
  return ''
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div data-visual-table class="max-h-[36rem] min-w-0 overflow-auto rounded-lg border border-border/70">
      <table
        class="w-full min-w-full border-collapse text-sm text-foreground"
        :class="{'min-w-[42rem]': node.columns.length > 5}"
      >
        <thead>
          <tr v-if="hasColumnGroups">
            <template v-for="group in columnGroups" :key="group.key">
              <th
                :colspan="group.columns.length"
                :rowspan="group.standalone ? 2 : 1"
                class="sticky top-0 z-20 border-b border-border/75 bg-muted/95 px-2.5 py-2 text-left align-middle text-xs font-semibold text-muted-foreground backdrop-blur-sm max-[520px]:px-1.5 max-[520px]:py-2"
                :class="firstColumnClass(node.columns.indexOf(group.columns[0]!), true)"
              >
                <button
                  v-if="group.standalone"
                  type="button"
                  class="group inline-flex max-w-full items-center gap-1.5 text-left font-medium text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                  :aria-label="sortLabel(group.columns[0]!)"
                  :title="sortLabel(group.columns[0]!)"
                  @click="toggleSort(group.columns[0]!)"
                >
                  <span class="truncate">{{ group.label }}</span>
                  <component :is="sortIcon(group.columns[0]!)" class="size-3.5 shrink-0 opacity-55 transition-opacity group-hover:opacity-100" aria-hidden="true" />
                </button>
                <span v-else>{{ group.label }}</span>
              </th>
            </template>
          </tr>
          <tr>
            <template v-for="(column, columnIndex) in node.columns" :key="column.key">
              <th
                v-if="!hasColumnGroups || column.group"
                class="sticky top-0 z-10 border-b border-border/75 bg-muted/95 px-2.5 py-2.5 text-left align-middle text-xs font-medium text-muted-foreground backdrop-blur-sm max-[520px]:px-1.5 max-[520px]:py-2"
                :class="[{'text-right tabular-nums': numericColumn(column)}, columnHeaderClass(columnIndex), hasColumnGroups ? 'top-8' : '']"
                :aria-sort="sortState(column)"
              >
                <button
                  type="button"
                  class="group inline-flex max-w-full items-center gap-1.5 text-left font-medium text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                  :aria-label="sortLabel(column)"
                  :title="sortLabel(column)"
                  @click="toggleSort(column)"
                >
                  <span class="truncate">{{ column.label }}</span>
                  <component :is="sortIcon(column)" class="size-3.5 shrink-0 opacity-55 transition-opacity group-hover:opacity-100" aria-hidden="true" />
                </button>
              </th>
            </template>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="item in sortedRows"
            :key="item.index"
            class="last:[&>td]:border-b-0 hover:[&>td]:bg-muted/60"
            :class="rowClass(item.row)"
            :data-row-kind="item.row.kind"
          >
            <td
              v-for="(column, columnIndex) in node.columns"
              :key="column.key"
              class="border-b border-border/75 px-2.5 py-2.5 text-left align-middle transition-colors max-[520px]:px-1.5 max-[520px]:py-2 motion-reduce:transition-none"
              :class="[{'text-right tabular-nums': numericColumn(column)}, firstColumnClass(columnIndex, false), stateClass(item.row.values[column.key])]"
              :title="cellDetail(item.row.values[column.key])"
            >
              <div v-if="columnIndex === 0 && item.row.group" class="mb-0.5 text-[0.68rem] font-medium uppercase tracking-wide text-muted-foreground">
                {{ item.row.group }}
              </div>
              <div v-if="columnIndex === 0 && item.row.note" class="mb-1 text-xs font-normal leading-snug text-muted-foreground">
                {{ item.row.note }}
              </div>
              <TableSparkline
                v-if="column.type === 'sparkline' && isSparkline(item.row.values[column.key])"
                :values="sparklineValues(item.row.values[column.key])"
              />
              <div v-else-if="column.type === 'heatmap'" class="rounded-md px-1.5 py-1" :class="[heatmapClass(column, item.row.values[column.key]), stateClass(item.row.values[column.key])]">
                {{ displayValue(column, item.row.values[column.key]) }}
              </div>
              <div v-else-if="column.type === 'bar'" class="relative min-w-28 overflow-hidden rounded-md bg-muted/70 px-1.5 py-1 max-[520px]:min-w-14">
                <i
                  class="absolute inset-y-0 left-0 rounded-[inherit] bg-chart-2/20"
                  :style="{width: barWidth(column, item.row.values[column.key])}"
                  aria-hidden="true"
                />
                <span class="relative z-10">{{ displayValue(column, item.row.values[column.key]) }}</span>
              </div>
              <span v-else-if="column.type === 'status'" class="inline-flex max-w-full rounded-full px-2 py-0.5 text-xs font-medium" :class="[statusClass(item.row, item.row.values[column.key]), stateClass(item.row.values[column.key])]">
                <span class="truncate">{{ displayValue(column, item.row.values[column.key]) }}</span>
              </span>
              <span v-else-if="column.type === 'delta'" :class="deltaClass(item.row.values[column.key])">
                {{ isPositiveDelta(item.row.values[column.key]) ? '+' : '' }}{{ displayValue(column, item.row.values[column.key]) }}
              </span>
              <template v-else-if="column.type === 'rank'">#{{ displayValue(column, item.row.values[column.key]) }}</template>
              <template v-else>{{ displayValue(column, item.row.values[column.key]) }}</template>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
