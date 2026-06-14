<script setup lang="ts">
import { ref, computed, watch, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'
import { formatMoney, formatPercent, trendClass } from '@/lib/format'

export interface CalendarEntry {
  date: string
  profitLoss?: number
  percent?: number
  changePercent?: number
  close?: number
  currency?: string
}

export type CalendarPeriod = 'day' | 'week' | 'month' | 'year'

type ViewMode = 'days' | 'months' | 'years'

const props = defineProps<{
  entries: CalendarEntry[]
  currency?: string
}>()

const emit = defineEmits<{
  navigate: [payload: { start: string; end: string }]
  'update:period': [period: CalendarPeriod]
}>()

const { t } = useI18n()

const period = ref<CalendarPeriod>('day')
const periods: CalendarPeriod[] = ['day', 'week', 'month', 'year']
const viewMode = ref<ViewMode>('days')

const currentYear = ref(new Date().getFullYear())
const currentMonth = ref(new Date().getMonth())

const EARLIEST_YEAR = 2010
const weekDays = ['一', '二', '三', '四', '五', '六', '日']

function switchPeriod(p: CalendarPeriod) {
  period.value = p
  viewMode.value = 'days'
  emit('update:period', p)
}

// ── Entry map ──

const entryMap = computed(() => {
  const map = new Map<string, CalendarEntry>()
  for (const e of props.entries) {
    map.set(e.date, e)
  }
  return map
})

// ── Day cells ──

interface DayCell {
  date: string
  day: number
  inMonth: boolean
  entry: CalendarEntry | null
}

const dayCells = computed((): DayCell[] => {
  const year = currentYear.value
  const month = currentMonth.value
  const firstDay = new Date(year, month, 1)
  const lastDay = new Date(year, month + 1, 0)

  let startDow = firstDay.getDay()
  if (startDow === 0) {
    startDow = 7
  }

  const cells: DayCell[] = []

  for (let i = 1; i < startDow; i++) {
    const d = new Date(year, month, 1 - (startDow - i))
    const iso = formatIso(d)
    cells.push({ date: iso, day: d.getDate(), inMonth: false, entry: entryMap.value.get(iso) ?? null })
  }

  for (let day = 1; day <= lastDay.getDate(); day++) {
    const d = new Date(year, month, day)
    const iso = formatIso(d)
    cells.push({ date: iso, day, inMonth: true, entry: entryMap.value.get(iso) ?? null })
  }

  const remainder = cells.length % 7
  if (remainder > 0) {
    const fill = 7 - remainder
    for (let i = 1; i <= fill; i++) {
      const d = new Date(year, month + 1, i)
      const iso = formatIso(d)
      cells.push({ date: iso, day: d.getDate(), inMonth: false, entry: entryMap.value.get(iso) ?? null })
    }
  }

  return cells
})

// ── Week rows (for week period) ──

interface WeekRow {
  label: string
  entry: CalendarEntry | null
}

const weekRows = computed((): WeekRow[] => {
  const rows: WeekRow[] = []
  const sorted = [...props.entries].sort((a, b) => a.date.localeCompare(b.date))
  for (const e of sorted) {
    const d = new Date(e.date)
    const endOfWeek = new Date(d)
    endOfWeek.setDate(d.getDate() + 6)
    const label = `${fmtShort(d)} - ${fmtShort(endOfWeek)}`
    rows.push({ label, entry: e })
  }
  return rows
})

// ── Month cells (for month period) ──

interface MonthCell {
  month: number
  label: string
  entry: CalendarEntry | null
}

const monthCells = computed((): MonthCell[] => {
  const cells: MonthCell[] = []
  for (let m = 0; m < 12; m++) {
    const key = `${currentYear.value}-${String(m + 1).padStart(2, '0')}`
    const entry = props.entries.find(e => e.date.startsWith(key)) ?? null
    cells.push({ month: m, label: `${m + 1}月`, entry })
  }
  return cells
})

// ── Year cells (for year period) ──

interface YearCell {
  year: number
  entry: CalendarEntry | null
}

const yearCells = computed((): YearCell[] => {
  const cells: YearCell[] = []
  for (const e of props.entries) {
    const year = parseInt(e.date.substring(0, 4), 10)
    if (!isNaN(year)) {
      cells.push({ year, entry: e })
    }
  }
  return cells.sort((a, b) => a.year - b.year)
})

// ── Year picker range ──

const yearRangeStart = computed(() => currentYear.value - (currentYear.value % 12))

const yearPickerCells = computed(() => {
  const start = yearRangeStart.value
  const cells: number[] = []
  for (let i = 0; i < 12; i++) {
    cells.push(start + i)
  }
  return cells
})

// ── Navigation ──

const canGoBack = computed(() => {
  if (viewMode.value === 'years') {
    return yearRangeStart.value > EARLIEST_YEAR
  }
  if (viewMode.value === 'months' || period.value === 'month' || period.value === 'year') {
    return currentYear.value > EARLIEST_YEAR
  }
  return currentYear.value > EARLIEST_YEAR || currentMonth.value > 0
})

const canGoForward = computed(() => {
  const now = new Date()
  if (viewMode.value === 'years') {
    return yearRangeStart.value + 12 <= now.getFullYear()
  }
  if (viewMode.value === 'months' || period.value === 'month' || period.value === 'year') {
    return currentYear.value < now.getFullYear()
  }
  return currentYear.value < now.getFullYear() ||
    (currentYear.value === now.getFullYear() && currentMonth.value < now.getMonth())
})

function navigateBack() {
  if (!canGoBack.value) {
    return
  }
  if (viewMode.value === 'years') {
    currentYear.value -= 12
    return
  }
  if (viewMode.value === 'months' || period.value === 'month' || period.value === 'year') {
    currentYear.value--
    emitNavigate()
    return
  }
  if (currentMonth.value === 0) {
    currentMonth.value = 11
    currentYear.value--
  } else {
    currentMonth.value--
  }
  emitNavigate()
}

function navigateForward() {
  if (!canGoForward.value) {
    return
  }
  if (viewMode.value === 'years') {
    currentYear.value += 12
    return
  }
  if (viewMode.value === 'months' || period.value === 'month' || period.value === 'year') {
    currentYear.value++
    emitNavigate()
    return
  }
  if (currentMonth.value === 11) {
    currentMonth.value = 0
    currentYear.value++
  } else {
    currentMonth.value++
  }
  emitNavigate()
}

function onTitleClick() {
  if (!titleClickable.value) {
    return
  }
  if (period.value === 'month') {
    viewMode.value = 'years'
    return
  }
  if (viewMode.value === 'days') {
    viewMode.value = 'months'
  } else if (viewMode.value === 'months') {
    viewMode.value = 'years'
  }
}

function selectMonth(m: number) {
  currentMonth.value = m
  viewMode.value = 'days'
  emitNavigate()
}

function selectYear(y: number) {
  currentYear.value = y
  if (period.value === 'year' || period.value === 'month') {
    viewMode.value = 'days'
    emitNavigate()
  } else {
    viewMode.value = 'months'
  }
}

// ── Title label ──

const titleLabel = computed(() => {
  if (viewMode.value === 'years') {
    return `${yearRangeStart.value} - ${yearRangeStart.value + 11}`
  }
  if (viewMode.value === 'months') {
    return `${currentYear.value}年`
  }
  if (period.value === 'year' || period.value === 'month') {
    return `${currentYear.value}年`
  }
  return `${currentYear.value}年${currentMonth.value + 1}月`
})

const titleClickable = computed(() => {
  if (viewMode.value === 'years') {
    return false
  }
  if (period.value === 'year') {
    return false
  }
  if (period.value === 'month' && viewMode.value === 'days') {
    return true
  }
  return true
})

// ── Helpers ──

function emitNavigate() {
  const start = new Date(currentYear.value, currentMonth.value, 1)
  const end = new Date(currentYear.value, currentMonth.value + 1, 0)
  emit('navigate', { start: formatIso(start), end: formatIso(end) })
}

function formatIso(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function fmtShort(d: Date): string {
  return `${d.getMonth() + 1}/${d.getDate()}`
}

function cellPct(entry: CalendarEntry | null): number {
  if (!entry) {
    return 0
  }
  return entry.percent ?? entry.changePercent ?? 0
}

function pctBg(pct: number): string {
  const abs = Math.abs(pct)
  if (abs < 0.1) {
    return 'bg-muted/30'
  }
  if (pct > 0) {
    if (abs < 1) { return 'bg-[var(--trend-up)]/10' }
    if (abs < 3) { return 'bg-[var(--trend-up)]/20' }
    if (abs < 5) { return 'bg-[var(--trend-up)]/35' }
    return 'bg-[var(--trend-up)]/50'
  }
  if (abs < 1) { return 'bg-[var(--trend-down)]/10' }
  if (abs < 3) { return 'bg-[var(--trend-down)]/20' }
  if (abs < 5) { return 'bg-[var(--trend-down)]/35' }
  return 'bg-[var(--trend-down)]/50'
}

function cellBg(entry: CalendarEntry | null): string {
  return pctBg(cellPct(entry))
}

watch(period, () => {
  currentYear.value = new Date().getFullYear()
  currentMonth.value = new Date().getMonth()
  viewMode.value = 'days'
  emitNavigate()
})

onMounted(emitNavigate)
</script>

<template>
  <div>
    <!-- Header: navigation + title + period toggle -->
    <div class="mb-3 flex items-center justify-between">
      <div class="flex items-center gap-1">
        <button
          class="rounded-md p-1.5 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:opacity-30"
          :disabled="!canGoBack"
          @click="navigateBack"
        >
          <ChevronLeft class="size-4" />
        </button>
        <button
          class="rounded-md px-2 py-1 text-sm font-medium transition-colors"
          :class="titleClickable ? 'text-foreground hover:bg-muted cursor-pointer' : 'text-foreground cursor-default'"
          @click="onTitleClick"
        >
          {{ titleLabel }}
        </button>
        <button
          class="rounded-md p-1.5 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:opacity-30"
          :disabled="!canGoForward"
          @click="navigateForward"
        >
          <ChevronRight class="size-4" />
        </button>
      </div>
      <div class="flex items-center rounded-md bg-muted/50 p-0.5">
        <button
          v-for="p in periods"
          :key="p"
          class="rounded px-2 py-0.5 text-[10px] font-medium transition-colors"
          :class="period === p ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
          @click="switchPeriod(p)"
        >
          {{ t(`portfolio.period.${p}`) }}
        </button>
      </div>
    </div>

    <!-- ═══ Day view (日) ═══ -->
    <template v-if="viewMode === 'days' && period === 'day'">
      <div class="mb-1 grid grid-cols-7 text-center">
        <span v-for="wd in weekDays" :key="wd" class="text-[10px] font-medium text-muted-foreground">
          {{ wd }}
        </span>
      </div>
      <div class="grid grid-cols-7 gap-1">
        <div
          v-for="cell in dayCells"
          :key="cell.date"
          class="relative flex flex-col items-center justify-center rounded-md border border-border/40 bg-background px-0.5 py-2 transition-all duration-100"
          :class="[
            cell.inMonth ? cellBg(cell.entry) : 'opacity-30',
            cell.inMonth ? 'hover:ring-2 hover:ring-inset hover:ring-primary/50' : '',
          ]"
        >
          <span
            class="text-[11px] tabular-nums"
            :class="cell.inMonth ? 'text-foreground' : 'text-muted-foreground'"
          >
            {{ cell.day }}
          </span>
          <template v-if="cell.inMonth && cell.entry">
            <span
              class="text-[10px] font-semibold tabular-nums leading-tight"
              :class="trendClass(cellPct(cell.entry))"
            >
              {{ formatPercent(cellPct(cell.entry)) }}
            </span>
            <span
              v-if="cell.entry.profitLoss != null"
              class="text-[9px] tabular-nums leading-tight text-foreground/60"
            >
              {{ formatMoney(cell.entry.profitLoss, cell.entry.currency ?? currency) }}
            </span>
          </template>
          <template v-else-if="cell.inMonth">
            <span class="text-[10px] tabular-nums text-muted-foreground/50">—</span>
          </template>
        </div>
      </div>
    </template>

    <!-- ═══ Picker / non-day views ═══ -->

    <!-- Month picker -->
    <template v-if="viewMode === 'months'">
      <div class="grid grid-cols-3 gap-2">
        <button
          v-for="m in 12"
          :key="m"
          class="rounded-lg border border-border/40 bg-background px-3 py-3 text-center text-sm font-medium transition-colors hover:bg-muted"
          :class="m - 1 === currentMonth ? 'ring-2 ring-primary/50' : ''"
          @click="selectMonth(m - 1)"
        >
          {{ m }}月
        </button>
      </div>
    </template>

    <!-- ═══ Year picker (drill-up from title) ═══ -->
    <template v-if="viewMode === 'years'">
      <div class="grid grid-cols-3 gap-2">
        <button
          v-for="y in yearPickerCells"
          :key="y"
          class="rounded-lg border border-border/40 bg-background px-3 py-3 text-center text-sm font-medium transition-colors hover:bg-muted"
          :class="[
            y === currentYear ? 'ring-2 ring-primary/50' : '',
            y > new Date().getFullYear() ? 'opacity-30 pointer-events-none' : '',
          ]"
          @click="selectYear(y)"
        >
          {{ y }}
        </button>
      </div>
    </template>

    <!-- ═══ Week view (周) ═══ -->
    <template v-if="viewMode === 'days' && period === 'week'">
      <div v-if="weekRows.length" class="space-y-1">
        <div
          v-for="row in weekRows"
          :key="row.label"
          class="flex items-center justify-between rounded-md border border-border/40 px-3 py-2 transition-colors"
          :class="cellBg(row.entry)"
        >
          <span class="text-sm text-foreground">{{ row.label }}</span>
          <div class="flex items-center gap-3">
            <span
              class="text-sm font-semibold tabular-nums"
              :class="trendClass(cellPct(row.entry))"
            >
              {{ formatPercent(cellPct(row.entry)) }}
            </span>
            <span
              v-if="row.entry?.profitLoss != null"
              class="text-xs tabular-nums text-foreground/60"
            >
              {{ formatMoney(row.entry.profitLoss, row.entry.currency ?? currency) }}
            </span>
          </div>
        </div>
      </div>
      <p v-else class="py-6 text-center text-sm text-muted-foreground">{{ t('portfolio.calendarEmpty') }}</p>
    </template>

    <!-- ═══ Month view (月) ═══ -->
    <template v-if="viewMode === 'days' && period === 'month'">
      <div class="grid grid-cols-3 gap-2">
        <div
          v-for="mc in monthCells"
          :key="mc.month"
          class="flex flex-col items-center justify-center rounded-lg border border-border/40 px-3 py-3 transition-colors"
          :class="cellBg(mc.entry)"
        >
          <span class="text-sm font-medium text-foreground">{{ mc.label }}</span>
          <span
            v-if="mc.entry"
            class="mt-0.5 text-xs font-semibold tabular-nums"
            :class="trendClass(cellPct(mc.entry))"
          >
            {{ formatPercent(cellPct(mc.entry)) }}
          </span>
          <span
            v-if="mc.entry?.profitLoss != null"
            class="text-[10px] tabular-nums text-foreground/60"
          >
            {{ formatMoney(mc.entry.profitLoss, mc.entry.currency ?? currency) }}
          </span>
          <span v-if="!mc.entry" class="mt-0.5 text-xs text-muted-foreground/50">—</span>
        </div>
      </div>
    </template>

    <!-- ═══ Year view (年) ═══ -->
    <template v-if="viewMode === 'days' && period === 'year'">
      <div v-if="yearCells.length" class="grid grid-cols-3 gap-2">
        <div
          v-for="yc in yearCells"
          :key="yc.year"
          class="flex flex-col items-center justify-center rounded-lg border border-border/40 px-3 py-3 transition-colors"
          :class="cellBg(yc.entry)"
        >
          <span class="text-sm font-medium text-foreground">{{ yc.year }}</span>
          <span
            v-if="yc.entry"
            class="mt-0.5 text-xs font-semibold tabular-nums"
            :class="trendClass(cellPct(yc.entry))"
          >
            {{ formatPercent(cellPct(yc.entry)) }}
          </span>
          <span
            v-if="yc.entry?.profitLoss != null"
            class="text-[10px] tabular-nums text-foreground/60"
          >
            {{ formatMoney(yc.entry.profitLoss, yc.entry.currency ?? currency) }}
          </span>
        </div>
      </div>
      <p v-else class="py-6 text-center text-sm text-muted-foreground">{{ t('portfolio.calendarEmpty') }}</p>
    </template>

  </div>
</template>
