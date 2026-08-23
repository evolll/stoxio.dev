<script setup lang="ts">
// Self-made date grid shared by the trade date picker and the gain/loss calendar's day view.
// Renders one of three drill levels (days / months / years) with prev/next navigation and a
// click-to-drill title, and leaves cell *content* to slots and cell *background* to class callbacks
// so a host can paint trend colors (calendar) or a selected fill (picker) without forking the grid.
// It owns only view state (year / month / viewMode, all v-model) — never data fetching — so hosts
// keep full control of when to load.
import { computed } from "vue";
import { ChevronLeft, ChevronRight } from "lucide-vue-next";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

type ViewMode = "days" | "months" | "years";

const props = withDefaults(
    defineProps<{
        year: number;
        month: number;
        viewMode: ViewMode;
        earliestYear?: number;
        latestYear?: number;
        latestMonth?: number;
        selectedDate?: string;
        collapsibleAtYears?: boolean;
        dayCellClass?: (date: string) => string;
        dayCellTooltip?: (date: string) => string | null | undefined;
    }>(),
    {
        earliestYear: 2010,
        latestYear: undefined,
        latestMonth: undefined,
        selectedDate: undefined,
        collapsibleAtYears: false,
        dayCellClass: undefined,
        dayCellTooltip: undefined,
    },
);

const emit = defineEmits<{
    "update:year": [number];
    "update:month": [number];
    "update:viewMode": [ViewMode];
    daySelect: [iso: string];
    monthSelect: [month: number];
    yearSelect: [year: number];
    collapse: [];
}>();

const weekDays = ["一", "二", "三", "四", "五", "六", "日"];

// ── Day cells (Mon-first 7-col grid with leading/trailing fill from adjacent months) ──

interface DayCell {
    date: string;
    day: number;
    inMonth: boolean;
}

const dayCells = computed((): DayCell[] => {
    const year = props.year;
    const month = props.month;
    const firstDay = new Date(year, month, 1);
    const lastDay = new Date(year, month + 1, 0);

    let startDow = firstDay.getDay();
    if (startDow === 0) {
        startDow = 7;
    }

    const cells: DayCell[] = [];
    for (let i = 1; i < startDow; i++) {
        const d = new Date(year, month, 1 - (startDow - i));
        cells.push({ date: formatIso(d), day: d.getDate(), inMonth: false });
    }
    for (let day = 1; day <= lastDay.getDate(); day++) {
        const d = new Date(year, month, day);
        cells.push({ date: formatIso(d), day, inMonth: true });
    }
    const remainder = cells.length % 7;
    if (remainder > 0) {
        for (let i = 1; i <= 7 - remainder; i++) {
            const d = new Date(year, month + 1, i);
            cells.push({ date: formatIso(d), day: d.getDate(), inMonth: false });
        }
    }
    return cells;
});

// ── Month / year picker cells ──

const monthCells = computed(() =>
    Array.from({ length: 12 }, (_, m) => ({ month: m, label: `${m + 1}月`, disabled: isFutureMonth(props.year, m) })),
);

const yearRangeStart = computed(() => props.year - (props.year % 12));

const yearPickerCells = computed(() => Array.from({ length: 12 }, (_, i) => yearRangeStart.value + i));

// ── Navigation (prev/next + title drill) ──

const now = new Date();
const latestYear = computed(() => props.latestYear ?? now.getFullYear());
const latestMonth = computed(() => props.latestMonth ?? now.getMonth());

const canGoBack = computed(() => {
    if (props.viewMode === "years") {
        return yearRangeStart.value > props.earliestYear;
    }
    if (props.viewMode === "months") {
        return props.year > props.earliestYear;
    }
    return props.year > props.earliestYear || props.month > 0;
});

const canGoForward = computed(() => {
    if (props.viewMode === "years") {
        return yearRangeStart.value + 12 <= latestYear.value;
    }
    if (props.viewMode === "months") {
        return props.year < latestYear.value;
    }
    return props.year < latestYear.value || (props.year === latestYear.value && props.month < latestMonth.value);
});

function navigateBack() {
    if (!canGoBack.value) {
        return;
    }
    if (props.viewMode === "years") {
        emit("update:year", props.year - 12);
        return;
    }
    if (props.viewMode === "months") {
        emit("update:year", props.year - 1);
        return;
    }
    if (props.month === 0) {
        emit("update:month", 11);
        emit("update:year", props.year - 1);
    } else {
        emit("update:month", props.month - 1);
    }
}

function navigateForward() {
    if (!canGoForward.value) {
        return;
    }
    if (props.viewMode === "years") {
        emit("update:year", props.year + 12);
        return;
    }
    if (props.viewMode === "months") {
        emit("update:year", props.year + 1);
        return;
    }
    if (props.month === 11) {
        emit("update:month", 0);
        emit("update:year", props.year + 1);
    } else {
        emit("update:month", props.month + 1);
    }
}

const titleLabel = computed(() => {
    if (props.viewMode === "years") {
        return `${yearRangeStart.value} - ${yearRangeStart.value + 11}`;
    }
    if (props.viewMode === "months") {
        return `${props.year}年`;
    }
    return `${props.year}年${props.month + 1}月`;
});

// ── Actions ──

function onTitleClick() {
    if (props.viewMode === "days") {
        emit("update:viewMode", "months");
        return;
    }
    if (props.viewMode === "months") {
        emit("update:viewMode", "years");
        return;
    }
    // Already at the top (years). A picker host (trade) collapses/closes; an inline host falls back
    // to the day view so there is always a way out of the year grid.
    if (props.collapsibleAtYears) {
        emit("collapse");
    } else {
        emit("update:viewMode", "days");
    }
}

function onDayClick(cell: DayCell) {
    emit("daySelect", cell.date);
}

function onMonthClick(m: number) {
    if (isFutureMonth(props.year, m)) {
        return;
    }
    emit("update:month", m);
    emit("update:viewMode", "days");
    emit("monthSelect", m);
}

function onYearClick(y: number) {
    if (y > latestYear.value) {
        return;
    }
    emit("update:year", y);
    emit("update:viewMode", "months");
    emit("yearSelect", y);
}

function formatIso(d: Date): string {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
}

function isFutureMonth(year: number, month: number): boolean {
    return year > latestYear.value || (year === latestYear.value && month > latestMonth.value);
}

function tooltipOf(cell: DayCell): string | null {
    if (!cell.inMonth || !props.dayCellTooltip) {
        return null;
    }
    return props.dayCellTooltip(cell.date) ?? null;
}
</script>

<template>
  <div>
    <!-- Header: prev / title (drill) / next -->
    <div class="mb-3 flex items-center justify-center gap-1">
      <button
        class="hover-surface rounded-md p-1.5 text-muted-foreground transition-colors disabled:opacity-30"
        :disabled="!canGoBack"
        @click="navigateBack"
      >
        <ChevronLeft class="size-4" />
      </button>
      <button
        class="hover-surface min-w-28 rounded-md px-2 py-1 text-center text-sm font-medium text-foreground transition-colors"
        @click="onTitleClick"
      >
        {{ titleLabel }}
      </button>
      <button
        class="hover-surface rounded-md p-1.5 text-muted-foreground transition-colors disabled:opacity-30"
        :disabled="!canGoForward"
        @click="navigateForward"
      >
        <ChevronRight class="size-4" />
      </button>
    </div>

    <!-- Days -->
    <template v-if="viewMode === 'days'">
      <div class="mb-1 grid grid-cols-7 text-center">
        <span v-for="wd in weekDays" :key="wd" class="text-[10px] font-medium text-muted-foreground">
          {{ wd }}
        </span>
      </div>
      <div class="grid grid-cols-7 gap-1">
        <Tooltip v-for="cell in dayCells" :key="cell.date">
          <TooltipTrigger as-child>
            <button
              type="button"
              class="cell-hover relative flex flex-col items-center justify-center rounded-md px-0.5 py-2"
              :class="[
                cell.inMonth ? (dayCellClass ? dayCellClass(cell.date) : '') : 'opacity-30 pointer-events-none',
                selectedDate === cell.date
                  ? 'bg-primary/80 text-primary-foreground [&_span]:text-primary-foreground'
                  : '',
              ]"
              :disabled="!cell.inMonth"
              @click="onDayClick(cell)"
            >
              <slot
                name="day-cell"
                :date="cell.date"
                :day="cell.day"
                :in-month="cell.inMonth"
                :is-selected="selectedDate === cell.date"
              >
                <span class="text-[11px] tabular-nums text-foreground">{{ cell.day }}</span>
              </slot>
            </button>
          </TooltipTrigger>
          <TooltipContent v-if="tooltipOf(cell)" class="tabular-nums">
            {{ tooltipOf(cell) }}
          </TooltipContent>
        </Tooltip>
      </div>
    </template>

    <!-- Months picker -->
    <template v-else-if="viewMode === 'months'">
      <div class="grid grid-cols-3 gap-2">
        <button
          v-for="mc in monthCells"
          :key="mc.month"
          type="button"
          class="cell-hover flex flex-col items-center justify-center rounded-lg px-3 py-3 text-center text-sm font-medium"
          :class="[
            mc.month === month ? 'bg-accent text-accent-foreground font-semibold' : '',
            mc.disabled ? 'opacity-30 pointer-events-none' : '',
          ]"
          :disabled="mc.disabled"
          @click="onMonthClick(mc.month)"
        >
          <slot name="month-cell" :month="mc.month" :label="mc.label">
            <span>{{ mc.label }}</span>
          </slot>
        </button>
      </div>
    </template>

    <!-- Years picker -->
    <template v-else>
      <div class="grid grid-cols-3 gap-2">
        <button
          v-for="y in yearPickerCells"
          :key="y"
          type="button"
          class="cell-hover flex flex-col items-center justify-center rounded-lg px-3 py-3 text-center text-sm font-medium"
          :class="[
            y === year ? 'bg-accent text-accent-foreground font-semibold' : '',
            y > latestYear ? 'opacity-30 pointer-events-none' : '',
          ]"
          :disabled="y > latestYear"
          @click="onYearClick(y)"
        >
          <slot name="year-cell" :year="y" :is-future="y > latestYear">
            <span>{{ y }}</span>
          </slot>
        </button>
      </div>
    </template>
  </div>
</template>
