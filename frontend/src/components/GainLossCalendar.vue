<script setup lang="ts">
// Gain/loss heatmap. The day view reuses the shared DatePanel grid (same cells/hover/drill as the
// trade date picker) with trend colors injected via the day-cell slot; the week/month/year views
// are aggregate layouts unique to this component. Navigation only owns view state — data is fetched
// by the host via the navigate event, emitted on any window change (deduped) so paging into history
// reloads exactly once.
import { computed, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { ChevronLeft, ChevronRight } from "lucide-vue-next";
import { formatMoney, formatPercent, trendClass } from "@/lib/format";
import DatePanel from "@/components/DatePanel.vue";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

export interface CalendarEntry {
    date: string;
    profitLoss?: number;
    percent?: number;
    changePercent?: number;
    close?: number;
    currency?: string;
}

export type CalendarPeriod = "day" | "week" | "month" | "year";

type ViewMode = "days" | "months" | "years";

const props = defineProps<{
    entries: CalendarEntry[];
    currency?: string;
    initialDate?: string;
    latestDate?: string;
}>();

const emit = defineEmits<{
    navigate: [payload: { start: string; end: string }];
    "update:period": [period: CalendarPeriod];
}>();

const { t } = useI18n();

const period = ref<CalendarPeriod>("day");
const periods: CalendarPeriod[] = ["day", "week", "month", "year"];
const viewMode = ref<ViewMode>("days");

const initial = readMonth(props.initialDate) ??
    readMonth(props.latestDate) ?? {
        year: new Date().getFullYear(),
        month: new Date().getMonth(),
    };
const currentYear = ref(initial.year);
const currentMonth = ref(initial.month);

const EARLIEST_YEAR = 2010;

// ── Entry map (by date) ──

const entryMap = computed(() => {
    const map = new Map<string, CalendarEntry>();
    for (const e of props.entries) {
        map.set(e.date, e);
    }
    return map;
});

// ── Week rows (week period) ──

interface WeekRow {
    label: string;
    entry: CalendarEntry | null;
}

interface DateRange {
    start: string;
    end: string;
}

const weekRows = computed((): WeekRow[] => {
    const rows: WeekRow[] = [];
    const range = monthRange();
    const sorted = props.entries
        .filter((entry) => weekOverlapsRange(entry, range))
        .sort((a, b) => a.date.localeCompare(b.date));
    for (const e of sorted) {
        const d = new Date(e.date);
        const endOfWeek = new Date(d);
        endOfWeek.setDate(d.getDate() + 6);
        rows.push({ label: `${fmtShort(d)} - ${fmtShort(endOfWeek)}`, entry: e });
    }
    return rows;
});

// ── Month cells (month period: 12 aggregate buckets for the current year) ──

interface MonthCell {
    month: number;
    label: string;
    entry: CalendarEntry | null;
}

const monthCells = computed((): MonthCell[] => {
    const cells: MonthCell[] = [];
    for (let m = 0; m < 12; m++) {
        const key = `${currentYear.value}-${String(m + 1).padStart(2, "0")}`;
        const entry = props.entries.find((e) => e.date.startsWith(key)) ?? null;
        cells.push({ month: m, label: `${m + 1}月`, entry });
    }
    return cells;
});

// ── Year cells (year period) ──

interface YearCell {
    year: number;
    entry: CalendarEntry | null;
}

const yearCells = computed((): YearCell[] => {
    const cells: YearCell[] = [];
    for (const e of props.entries) {
        const year = parseInt(e.date.substring(0, 4), 10);
        if (!isNaN(year)) {
            cells.push({ year, entry: e });
        }
    }
    return cells.sort((a, b) => a.year - b.year);
});

// ── Navigation for non-day periods (week steps by month; month/year step by year) ──
// The day period delegates its header/nav/drill to DatePanel; the aggregate periods keep their own
// prev/next here since their bodies are not date grids.

const latest = computed(
    () =>
        readMonth(props.latestDate) ?? {
            year: new Date().getFullYear(),
            month: new Date().getMonth(),
        },
);

const stepsByYear = computed(() => period.value === "month" || period.value === "year");

const canGoBack = computed(() => {
    if (stepsByYear.value) {
        return currentYear.value > EARLIEST_YEAR;
    }
    return currentYear.value > EARLIEST_YEAR || currentMonth.value > 0;
});

const canGoForward = computed(() => {
    if (stepsByYear.value) {
        return currentYear.value < latest.value.year;
    }
    return (
        currentYear.value < latest.value.year ||
        (currentYear.value === latest.value.year && currentMonth.value < latest.value.month)
    );
});

function navigateBack() {
    if (!canGoBack.value) {
        return;
    }
    if (stepsByYear.value) {
        currentYear.value--;
        return;
    }
    if (currentMonth.value === 0) {
        currentMonth.value = 11;
        currentYear.value--;
    } else {
        currentMonth.value--;
    }
}

function navigateForward() {
    if (!canGoForward.value) {
        return;
    }
    if (stepsByYear.value) {
        currentYear.value++;
        return;
    }
    if (currentMonth.value === 11) {
        currentMonth.value = 0;
        currentYear.value++;
    } else {
        currentMonth.value++;
    }
}

const aggregateTitle = computed(() => {
    if (stepsByYear.value) {
        return `${currentYear.value}年`;
    }
    return `${currentYear.value}年${currentMonth.value + 1}月`;
});

function switchPeriod(p: CalendarPeriod) {
    period.value = p;
    viewMode.value = "days";
    emit("update:period", p);
}

// ── Navigate emission (host fetches on this) ──
// One window = the visible month. We emit it whenever the shown month changes while in the day grid,
// and on period switch. A dedup key absorbs the double-trigger when a period switch also moves the
// month, and the batched watch coalesces the month+year pair of a single boundary step into one emit.

let lastKey = "";

function monthRange(): DateRange {
    const start = new Date(currentYear.value, currentMonth.value, 1);
    const end = new Date(currentYear.value, currentMonth.value + 1, 0);
    return { start: formatIso(start), end: formatIso(end) };
}

function emitNavigate() {
    const range = monthRange();
    const key = `${period.value}|${range.start}|${range.end}`;
    if (key === lastKey) {
        return;
    }
    lastKey = key;
    emit("navigate", range);
}

// Emit when the visible window changes while in the day grid. Watching viewMode too is what makes
// landing back on the day view (from the month/year picker) reload even when the picked month equals
// the one shown before drilling — the key dedup then absorbs any redundant trigger.
watch([currentYear, currentMonth, viewMode], () => {
    if (viewMode.value === "days") {
        emitNavigate();
    }
});

// Switching period resets to the current month and reloads (the host also replaces its window on
// update:period). Explicit emit because year/month may be unchanged, which wouldn't trip the watch.
watch(period, () => {
    currentYear.value = latest.value.year;
    currentMonth.value = latest.value.month;
    viewMode.value = "days";
    emitNavigate();
});

watch(
    () => [props.initialDate, props.latestDate],
    () => {
        const target = readMonth(props.initialDate) ?? readMonth(props.latestDate);
        if (!target) {
            return;
        }
        currentYear.value = target.year;
        currentMonth.value = target.month;
        viewMode.value = "days";
    },
);

onMounted(emitNavigate);

// ── Helpers ──

function fmtShort(d: Date): string {
    return `${d.getMonth() + 1}/${d.getDate()}`;
}

function weekOverlapsRange(entry: CalendarEntry, range: DateRange): boolean {
    const start = new Date(entry.date);
    const end = new Date(start);
    end.setDate(start.getDate() + 6);
    return entry.date <= range.end && formatIso(end) >= range.start;
}

function formatIso(d: Date): string {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
}

function readMonth(value: string | undefined): { year: number; month: number } | null {
    if (!value || value.length < DATE_LENGTH) {
        return null;
    }
    const parts = value.slice(0, DATE_LENGTH).split("-");
    if (parts.length !== 3) {
        return null;
    }
    const year = Number(parts[0]);
    const month = Number(parts[1]);
    if (!Number.isInteger(year) || !Number.isInteger(month) || month < 1 || month > 12) {
        return null;
    }
    return { year, month: month - 1 };
}

const DATE_LENGTH = 10;

function cellPct(entry: CalendarEntry | null): number {
    if (!entry) {
        return 0;
    }
    return entry.percent ?? entry.changePercent ?? 0;
}

function pctBg(pct: number): string {
    const abs = Math.abs(pct);
    if (abs < 0.1) {
        return "bg-muted/30";
    }
    if (pct > 0) {
        if (abs < 1) {
            return "bg-[var(--trend-up)]/10";
        }
        if (abs < 3) {
            return "bg-[var(--trend-up)]/20";
        }
        if (abs < 5) {
            return "bg-[var(--trend-up)]/35";
        }
        return "bg-[var(--trend-up)]/50";
    }
    if (abs < 1) {
        return "bg-[var(--trend-down)]/10";
    }
    if (abs < 3) {
        return "bg-[var(--trend-down)]/20";
    }
    if (abs < 5) {
        return "bg-[var(--trend-down)]/35";
    }
    return "bg-[var(--trend-down)]/50";
}

function cellBg(entry: CalendarEntry | null): string {
    return pctBg(cellPct(entry));
}

// Background class for one calendar date, used by DatePanel's day-cell via :day-cell-class.
function dayCellBg(date: string): string {
    return cellBg(entryMap.value.get(date) ?? null);
}

function quoteTooltip(entry: CalendarEntry | null | undefined): string | null {
    if (entry?.close == null || Number.isNaN(entry.close)) {
        return null;
    }
    return `${t("portfolio.calendarQuote")}: ${formatMoney(entry.close, entry.currency ?? props.currency)}`;
}

function dayCellTooltip(date: string): string | null {
    return quoteTooltip(entryMap.value.get(date));
}
</script>

<template>
  <div>
    <!-- Period toggle (top-right of both day and aggregate layouts) -->
    <div class="mb-3 flex items-center justify-end">
      <div class="flex items-center rounded-md bg-muted/50 p-0.5">
        <button
          v-for="p in periods"
          :key="p"
          class="rounded px-2 py-0.5 text-[10px] font-medium transition-colors"
          :class="period === p ? 'bg-background text-foreground shadow-sm' : 'hover-surface text-muted-foreground'"
          @click="switchPeriod(p)"
        >
          {{ t(`portfolio.period.${p}`) }}
        </button>
      </div>
    </div>

    <!-- ═══ Day period: shared DatePanel grid with trend-colored day cells ═══ -->
    <DatePanel
      v-if="period === 'day'"
      v-model:year="currentYear"
      v-model:month="currentMonth"
      v-model:view-mode="viewMode"
      :earliest-year="EARLIEST_YEAR"
      :latest-year="latest.year"
      :latest-month="latest.month"
      :day-cell-class="dayCellBg"
      :day-cell-tooltip="dayCellTooltip"
    >
      <template #day-cell="{ date, day, inMonth }">
        <span class="text-[11px] tabular-nums" :class="inMonth ? 'text-foreground' : 'text-muted-foreground'">
          {{ day }}
        </span>
        <template v-if="inMonth && entryMap.get(date)">
          <span
            class="text-[10px] font-semibold tabular-nums leading-tight"
            :class="trendClass(cellPct(entryMap.get(date) ?? null))"
          >
            {{ formatPercent(cellPct(entryMap.get(date) ?? null)) }}
          </span>
          <span
            v-if="entryMap.get(date)?.profitLoss != null"
            class="text-[9px] tabular-nums leading-tight text-foreground/60"
          >
            {{ formatMoney(entryMap.get(date)!.profitLoss!, entryMap.get(date)?.currency ?? currency) }}
          </span>
        </template>
        <template v-else-if="inMonth">
          <span class="text-[10px] tabular-nums text-muted-foreground/50">—</span>
        </template>
      </template>
    </DatePanel>

    <!-- ═══ Aggregate periods (week / month / year): own header + body ═══ -->
    <template v-else>
      <div class="mb-3 flex items-center justify-center gap-1">
        <button
          class="hover-surface rounded-md p-1.5 text-muted-foreground transition-colors disabled:opacity-30"
          :disabled="!canGoBack"
          @click="navigateBack"
        >
          <ChevronLeft class="size-4" />
        </button>
        <span class="min-w-28 px-2 py-1 text-center text-sm font-medium text-foreground">{{ aggregateTitle }}</span>
        <button
          class="hover-surface rounded-md p-1.5 text-muted-foreground transition-colors disabled:opacity-30"
          :disabled="!canGoForward"
          @click="navigateForward"
        >
          <ChevronRight class="size-4" />
        </button>
      </div>

      <!-- Week -->
      <div v-if="period === 'week'">
        <div v-if="weekRows.length" class="space-y-1">
          <Tooltip v-for="row in weekRows" :key="row.label">
            <TooltipTrigger as-child>
              <div class="cell-hover flex items-center justify-between rounded-md px-3 py-2" :class="cellBg(row.entry)">
                <span class="text-sm text-foreground">{{ row.label }}</span>
                <div class="flex items-center gap-3">
                  <span class="text-sm font-semibold tabular-nums" :class="trendClass(cellPct(row.entry))">
                    {{ formatPercent(cellPct(row.entry)) }}
                  </span>
                  <span v-if="row.entry?.profitLoss != null" class="text-xs tabular-nums text-foreground/60">
                    {{ formatMoney(row.entry.profitLoss, row.entry.currency ?? currency) }}
                  </span>
                </div>
              </div>
            </TooltipTrigger>
            <TooltipContent v-if="quoteTooltip(row.entry)" class="tabular-nums">
              {{ quoteTooltip(row.entry) }}
            </TooltipContent>
          </Tooltip>
        </div>
        <p v-else class="py-6 text-center text-sm text-muted-foreground">{{ t("portfolio.calendarEmpty") }}</p>
      </div>

      <!-- Month -->
      <div v-else-if="period === 'month'" class="grid grid-cols-3 gap-2">
        <Tooltip v-for="mc in monthCells" :key="mc.month">
          <TooltipTrigger as-child>
            <div
              class="cell-hover flex flex-col items-center justify-center rounded-lg px-3 py-3"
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
              <span v-if="mc.entry?.profitLoss != null" class="text-[10px] tabular-nums text-foreground/60">
                {{ formatMoney(mc.entry.profitLoss, mc.entry.currency ?? currency) }}
              </span>
              <span v-if="!mc.entry" class="mt-0.5 text-xs text-muted-foreground/50">—</span>
            </div>
          </TooltipTrigger>
          <TooltipContent v-if="quoteTooltip(mc.entry)" class="tabular-nums">
            {{ quoteTooltip(mc.entry) }}
          </TooltipContent>
        </Tooltip>
      </div>

      <!-- Year -->
      <div v-else>
        <div v-if="yearCells.length" class="grid grid-cols-3 gap-2">
          <Tooltip v-for="yc in yearCells" :key="yc.year">
            <TooltipTrigger as-child>
              <div
                class="cell-hover flex flex-col items-center justify-center rounded-lg px-3 py-3"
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
                <span v-if="yc.entry?.profitLoss != null" class="text-[10px] tabular-nums text-foreground/60">
                  {{ formatMoney(yc.entry.profitLoss, yc.entry.currency ?? currency) }}
                </span>
              </div>
            </TooltipTrigger>
            <TooltipContent v-if="quoteTooltip(yc.entry)" class="tabular-nums">
              {{ quoteTooltip(yc.entry) }}
            </TooltipContent>
          </Tooltip>
        </div>
        <p v-else class="py-6 text-center text-sm text-muted-foreground">{{ t("portfolio.calendarEmpty") }}</p>
      </div>
    </template>
  </div>
</template>
