<script setup lang="ts">
// Date + time picker for recording a trade. Uses the shared self-made DatePanel grid (month/year
// drill, no native <select>) plus three self-made TimeColumnSelect fields (hour/minute/second), each
// both typeable and a dropdown. Opening an empty picker pre-fills the time with the current time so
// picking a day yields "now" without extra clicks, but nothing is emitted until the user actually
// picks a date / changes the time / hits 此刻 — that keeps modelValue empty, which TradeDialog reads
// as "use current time". Outbound v-model contract: ISO `YYYY-MM-DDTHH:MM:SS±HH:MM` carrying the
// browser's local UTC offset (the wall-clock time the user picked, in their own timezone).
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { CalendarIcon } from "lucide-vue-next";
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover";
import { Button } from "@/components/ui/button";
import DatePanel from "@/components/DatePanel.vue";
import TimeColumnSelect from "@/components/TimeColumnSelect.vue";

const props = defineProps<{
    modelValue?: string;
    placeholder?: string;
}>();

const emit = defineEmits<{
    "update:modelValue": [value: string];
}>();

const { t } = useI18n();

const open = ref(false);
const hour = ref("00");
const minute = ref("00");
const second = ref("00");
// The picked day as 'YYYY-MM-DD', or undefined when nothing is selected.
const selectedIso = ref<string | undefined>(undefined);

// DatePanel view state (month is 0-based). Defaults to the current month; realigned on open.
const today = new Date();
const panelYear = ref(today.getFullYear());
const panelMonth = ref(today.getMonth());
const panelViewMode = ref<"days" | "months" | "years">("days");

// Guards the [hour, minute, second] emit-watch so it does not fire while we sync from an inbound
// modelValue or pre-fill the current time on open (only a real user change should re-emit).
let syncing = false;

// Keep local state in sync with an externally-set value. An empty value clears the selection.
watch(
    () => props.modelValue,
    (val) => {
        syncing = true;
        try {
            if (!val) {
                selectedIso.value = undefined;
                hour.value = "00";
                minute.value = "00";
                second.value = "00";
                return;
            }
            const d = new Date(val);
            if (isNaN(d.getTime())) {
                return;
            }
            selectedIso.value = formatIso(d);
            panelYear.value = d.getFullYear();
            panelMonth.value = d.getMonth();
            hour.value = String(d.getHours()).padStart(2, "0");
            minute.value = String(d.getMinutes()).padStart(2, "0");
            second.value = String(d.getSeconds()).padStart(2, "0");
        } finally {
            syncing = false;
        }
    },
    { immediate: true },
);

// Opening an unset picker pre-fills the time with the current time and aligns the grid to this
// month, so a subsequent day click lands on "now". We do NOT set selectedIso or emit here — an
// opened-then-dismissed picker must leave modelValue empty (TradeDialog treats empty as "now").
watch(open, (isOpen) => {
    if (isOpen) {
        panelViewMode.value = "days";
        if (!selectedIso.value) {
            syncing = true;
            const now = new Date();
            panelYear.value = now.getFullYear();
            panelMonth.value = now.getMonth();
            hour.value = String(now.getHours()).padStart(2, "0");
            minute.value = String(now.getMinutes()).padStart(2, "0");
            second.value = String(now.getSeconds()).padStart(2, "0");
            syncing = false;
        }
    }
});

function onDaySelect(iso: string) {
    selectedIso.value = iso;
    emitValue();
}

// Re-emit when the user changes the time, but only once a day is picked (time alone is meaningless)
// and never while syncing an inbound modelValue (see `syncing` above).
watch([hour, minute, second], () => {
    if (!syncing && selectedIso.value) {
        emitValue();
    }
});

function emitValue() {
    if (!selectedIso.value) {
        emit("update:modelValue", "");
        return;
    }
    // The user picks a wall-clock time in their own timezone, so emit that local time with the
    // browser's actual UTC offset for that date (handles non-+8 users and DST), not a fixed +08:00.
    emit("update:modelValue", `${selectedIso.value}T${hour.value}:${minute.value}:${second.value}${localOffset()}`);
}

// The browser's UTC offset for the currently picked date, as "+08:00" / "-05:00". Computed per date
// so a DST boundary in the picked day yields the right offset.
function localOffset(): string {
    const [y, m, d] = (selectedIso.value ?? formatIso(new Date())).split("-").map(Number);
    const dt = new Date(y, m - 1, d, Number(hour.value), Number(minute.value), Number(second.value));
    // getTimezoneOffset() is minutes BEHIND UTC (positive when local is west of UTC), so negate it.
    const offsetMin = -dt.getTimezoneOffset();
    const sign = offsetMin >= 0 ? "+" : "-";
    const abs = Math.abs(offsetMin);
    const hh = String(Math.floor(abs / 60)).padStart(2, "0");
    const mm = String(abs % 60).padStart(2, "0");
    return `${sign}${hh}:${mm}`;
}

function setNow() {
    const now = new Date();
    selectedIso.value = formatIso(now);
    panelYear.value = now.getFullYear();
    panelMonth.value = now.getMonth();
    panelViewMode.value = "days";
    hour.value = String(now.getHours()).padStart(2, "0");
    minute.value = String(now.getMinutes()).padStart(2, "0");
    second.value = String(now.getSeconds()).padStart(2, "0");
    emitValue();
}

function formatIso(d: Date): string {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
}

const displayText = computed(() => {
    if (!selectedIso.value) {
        return "";
    }
    return `${selectedIso.value} ${hour.value}:${minute.value}:${second.value}`;
});
</script>

<template>
  <Popover v-model:open="open">
    <PopoverTrigger as-child>
      <Button
        variant="outline"
        class="w-full justify-start text-left font-normal"
        :class="{ 'text-muted-foreground': !displayText }"
      >
        <CalendarIcon class="mr-2 size-4" />
        {{ displayText || placeholder || t("trade.dateHint") }}
      </Button>
    </PopoverTrigger>
    <PopoverContent class="w-auto p-3" align="start">
      <DatePanel
        v-model:year="panelYear"
        v-model:month="panelMonth"
        v-model:view-mode="panelViewMode"
        :selected-date="selectedIso"
        collapsible-at-years
        @day-select="onDaySelect"
        @collapse="open = false"
      />
      <div class="mt-2 flex items-center gap-1.5 border-t pt-2">
        <TimeColumnSelect v-model="hour" :max="23" :aria-label="t('common.hour')" />
        <span class="text-muted-foreground">:</span>
        <TimeColumnSelect v-model="minute" :max="59" :aria-label="t('common.minute')" />
        <span class="text-muted-foreground">:</span>
        <TimeColumnSelect v-model="second" :max="59" :aria-label="t('common.second')" />
        <Button variant="ghost" size="sm" class="ml-auto text-xs" @click="setNow">
          {{ t("common.now") }}
        </Button>
      </div>
    </PopoverContent>
  </Popover>
</template>
