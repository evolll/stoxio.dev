<script setup lang="ts">
import { computed, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { CalendarDays, X } from "lucide-vue-next";
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover";
import { Button } from "@/components/ui/button";
import DatePanel from "@/components/DatePanel.vue";

const props = withDefaults(
    defineProps<{
        modelValue?: string | null;
        placeholder?: string;
        minDate?: string;
        clearable?: boolean;
        disabled?: boolean;
    }>(),
    {
        modelValue: null,
        placeholder: "",
        minDate: undefined,
        clearable: false,
        disabled: false,
    },
);

const emit = defineEmits<{
    "update:modelValue": [value: string | null];
}>();

const { t } = useI18n();
const open = shallowRef(false);
const today = new Date();
const panelYear = shallowRef(today.getFullYear());
const panelMonth = shallowRef(today.getMonth());
const panelViewMode = shallowRef<"days" | "months" | "years">("days");

const latestYear = computed(() => today.getFullYear() + 20);
const selectedDate = computed(() => props.modelValue || undefined);
const displayText = computed(() => props.modelValue || props.placeholder || t("portfolioPlans.selectDate"));

watch(open, (isOpen) => {
    if (!isOpen) {
        return;
    }
    panelViewMode.value = "days";
    const date = parseDate(props.modelValue) ?? new Date();
    panelYear.value = date.getFullYear();
    panelMonth.value = date.getMonth();
});

function parseDate(value: string | null | undefined): Date | null {
    if (!value) {
        return null;
    }
    const [year, month, day] = value.split("-").map(Number);
    if (!year || !month || !day) {
        return null;
    }
    return new Date(year, month - 1, day);
}

function isBlocked(date: string): boolean {
    return Boolean(props.minDate && date < props.minDate);
}

function dayClass(date: string): string {
    return isBlocked(date) ? "pointer-events-none opacity-30" : "";
}

function onDaySelect(date: string) {
    if (isBlocked(date)) {
        return;
    }
    emit("update:modelValue", date);
    open.value = false;
}

function clear() {
    emit("update:modelValue", null);
}
</script>

<template>
  <div class="flex min-w-0 items-center gap-1">
    <Popover v-model:open="open">
      <PopoverTrigger as-child>
        <Button
          type="button"
          variant="outline"
          class="min-w-0 flex-1 justify-start text-left font-normal"
          :disabled="props.disabled"
          :class="{ 'text-muted-foreground': !props.modelValue }"
        >
          <CalendarDays class="mr-2 size-4 shrink-0" />
          <span class="truncate">{{ displayText }}</span>
        </Button>
      </PopoverTrigger>
      <PopoverContent class="w-auto p-3" align="start">
        <DatePanel
          v-model:year="panelYear"
          v-model:month="panelMonth"
          v-model:view-mode="panelViewMode"
          :earliest-year="today.getFullYear() - 1"
          :latest-year="latestYear"
          :latest-month="11"
          :selected-date="selectedDate"
          :day-cell-class="dayClass"
          @day-select="onDaySelect"
        />
      </PopoverContent>
    </Popover>
    <Button
      v-if="props.clearable && props.modelValue"
      type="button"
      variant="ghost"
      size="icon-sm"
      class="size-9 shrink-0"
      :disabled="props.disabled"
      :aria-label="t('portfolioPlans.clearDate')"
      :title="t('portfolioPlans.clearDate')"
      @click="clear"
    >
      <X class="size-4" />
    </Button>
  </div>
</template>
