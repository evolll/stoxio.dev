<script setup lang="ts">
import { computed, reactive, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Eye, Loader2, Save, X } from "lucide-vue-next";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import InvestmentPlanDatePicker from "@/components/portfolio/InvestmentPlanDatePicker.vue";
import type {
    InvestmentPlan,
    InvestmentPlanFrequency,
    InvestmentPlanPreview,
    InvestmentPlanRequest,
    InvestmentPlanRuleRequest,
} from "@/lib/types";

export type InvestmentPlanFormValue =
    | InvestmentPlanRequest
    | (InvestmentPlanRuleRequest & {
          instrumentId: string;
          startDate: string;
      });

const props = withDefaults(
    defineProps<{
        plan?: InvestmentPlan | null;
        initialInstrumentId?: string;
        initialCurrency: string;
        lockInstrument?: boolean;
        showCancelButton?: boolean;
        compact?: boolean;
        busy?: boolean;
        previewLoading?: boolean;
        previews?: InvestmentPlanPreview[];
    }>(),
    {
        plan: null,
        initialInstrumentId: "",
        lockInstrument: false,
        showCancelButton: true,
        compact: false,
        busy: false,
        previewLoading: false,
        previews: () => [],
    },
);

const emit = defineEmits<{
    submit: [value: InvestmentPlanFormValue];
    preview: [value: InvestmentPlanFormValue];
    cancel: [];
}>();

const { t } = useI18n();
const error = shallowRef("");
const todayIso = formatIso(new Date());

const form = reactive({
    instrumentId: "",
    amount: 1000,
    currency: props.initialCurrency,
    frequency: "DAILY" as InvestmentPlanFrequency,
    weekday: "",
    dayOfMonth: "",
    executionTime: "09:30",
    startDate: todayIso,
    endDate: null as string | null,
});

const editing = computed(() => Boolean(props.plan));
const weekdays = computed(() =>
    [1, 2, 3, 4, 5, 6, 7].map((day) => ({
        value: String(day),
        label: t(`portfolioPlans.weekdays.${day}`),
    })),
);
const dayOptions = computed(() => Array.from({ length: 31 }, (_, index) => String(index + 1)));

watch(() => [props.plan?.id, props.initialInstrumentId], syncFromPlan, { immediate: true });
watch(
    () => props.initialCurrency,
    (currency) => {
        if (!editing.value) {
            form.currency = currency;
        }
    },
);

function syncFromPlan() {
    const plan = props.plan;
    if (!plan) {
        form.instrumentId = props.initialInstrumentId;
        form.amount = 1000;
        form.currency = props.initialCurrency;
        form.frequency = "DAILY";
        form.weekday = "";
        form.dayOfMonth = "";
        form.executionTime = "09:30";
        form.startDate = todayIso;
        form.endDate = null;
        error.value = "";
        return;
    }
    form.instrumentId = plan.instrumentId;
    form.amount = plan.amount.amount;
    form.currency = plan.amount.currency;
    form.frequency = plan.frequency;
    form.weekday = plan.weekday?.toString() ?? "";
    form.dayOfMonth = plan.dayOfMonth?.toString() ?? "";
    form.executionTime = plan.executionTime.slice(0, 5);
    form.startDate = plan.startDate;
    form.endDate = plan.endDate;
    error.value = "";
}

function currentValue(): InvestmentPlanFormValue {
    const value: InvestmentPlanRequest = {
        instrumentId: form.instrumentId.trim(),
        amount: Number(form.amount),
        currency: form.currency.trim().toUpperCase(),
        frequency: form.frequency,
        weekday: form.frequency === "WEEKLY" && form.weekday ? Number(form.weekday) : null,
        dayOfMonth: form.frequency === "MONTHLY" && form.dayOfMonth ? Number(form.dayOfMonth) : null,
        executionTime: form.executionTime,
        startDate: form.startDate,
        endDate: form.endDate || null,
    };
    return value;
}

function validate(): InvestmentPlanFormValue | null {
    const value = currentValue();
    if (!value.instrumentId) {
        error.value = t("portfolioPlans.validation.instrument");
        return null;
    }
    if (!Number.isFinite(value.amount) || value.amount <= 0) {
        error.value = t("portfolioPlans.validation.amount");
        return null;
    }
    if (!value.currency) {
        error.value = t("portfolioPlans.validation.currency");
        return null;
    }
    if (!value.executionTime || !value.startDate) {
        error.value = t("portfolioPlans.validation.schedule");
        return null;
    }
    if (value.frequency === "WEEKLY" && !value.weekday) {
        error.value = t("portfolioPlans.validation.weekday");
        return null;
    }
    if (value.frequency === "MONTHLY" && !value.dayOfMonth) {
        error.value = t("portfolioPlans.validation.dayOfMonth");
        return null;
    }
    if (value.endDate && value.endDate < value.startDate) {
        error.value = t("portfolioPlans.validation.endDate");
        return null;
    }
    error.value = "";
    return value;
}

function requestPreview() {
    const value = validate();
    if (value) {
        emit("preview", value);
    }
}

function submit() {
    const value = validate();
    if (value) {
        emit("submit", value);
    }
}

function formatIso(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, "0");
    const day = String(date.getDate()).padStart(2, "0");
    return `${year}-${month}-${day}`;
}
</script>

<template>
  <section :class="props.compact ? 'pb-0' : 'pb-6'">
    <div class="mb-4 flex items-start justify-between gap-3">
      <div>
        <p class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          {{ editing ? t("portfolioPlans.editPlan") : t("portfolioPlans.newPlan") }}
        </p>
        <h2 class="mt-1 text-lg font-semibold tracking-tight text-foreground">
          {{ editing ? t("portfolioPlans.editTitle") : t("portfolioPlans.createTitle") }}
        </h2>
      </div>
      <Button
        v-if="props.showCancelButton"
        type="button"
        variant="ghost"
        size="icon-sm"
        class="size-9"
        :aria-label="t('common.close')"
        :title="t('common.close')"
        @click="emit('cancel')"
      >
        <X class="size-4" />
      </Button>
    </div>

    <form class="space-y-4" @submit.prevent="submit">
      <label class="block space-y-1.5">
        <span class="text-sm font-medium">{{ t("portfolioPlans.instrument") }}</span>
        <Input
          v-model="form.instrumentId"
          :disabled="editing || props.lockInstrument || props.busy"
          :placeholder="t('portfolioPlans.instrumentPlaceholder')"
          autocomplete="off"
        />
      </label>

      <div class="grid gap-3 sm:grid-cols-[1fr_7rem]">
        <label class="block space-y-1.5">
          <span class="text-sm font-medium">{{ t("portfolioPlans.amount") }}</span>
          <Input v-model.number="form.amount" type="number" min="0.01" step="0.01" :disabled="props.busy" />
        </label>
        <label class="block space-y-1.5">
          <span class="text-sm font-medium">{{ t("portfolioPlans.currency") }}</span>
          <Input v-model="form.currency" maxlength="8" :disabled="props.busy" />
        </label>
      </div>

      <div class="grid gap-3 sm:grid-cols-2">
        <label class="block space-y-1.5">
          <span class="text-sm font-medium">{{ t("portfolioPlans.frequency") }}</span>
          <Select v-model="form.frequency" :disabled="props.busy">
            <SelectTrigger><SelectValue :placeholder="t('portfolioPlans.frequency')" /></SelectTrigger>
            <SelectContent>
              <SelectItem value="DAILY">{{ t("portfolioPlans.frequencies.DAILY") }}</SelectItem>
              <SelectItem value="WEEKLY">{{ t("portfolioPlans.frequencies.WEEKLY") }}</SelectItem>
              <SelectItem value="MONTHLY">{{ t("portfolioPlans.frequencies.MONTHLY") }}</SelectItem>
            </SelectContent>
          </Select>
        </label>
        <label class="block space-y-1.5">
          <span class="text-sm font-medium">{{ t("portfolioPlans.executionTime") }}</span>
          <Input v-model="form.executionTime" type="time" :disabled="props.busy" />
        </label>
      </div>

      <label v-if="form.frequency === 'WEEKLY'" class="block space-y-1.5">
        <span class="text-sm font-medium">{{ t("portfolioPlans.weekday") }}</span>
        <Select v-model="form.weekday" :disabled="props.busy">
          <SelectTrigger><SelectValue :placeholder="t('portfolioPlans.weekday')" /></SelectTrigger>
          <SelectContent>
            <SelectItem v-for="day in weekdays" :key="day.value" :value="day.value">{{ day.label }}</SelectItem>
          </SelectContent>
        </Select>
      </label>

      <label v-if="form.frequency === 'MONTHLY'" class="block space-y-1.5">
        <span class="text-sm font-medium">{{ t("portfolioPlans.dayOfMonth") }}</span>
        <Select v-model="form.dayOfMonth" :disabled="props.busy">
          <SelectTrigger><SelectValue :placeholder="t('portfolioPlans.dayOfMonth')" /></SelectTrigger>
          <SelectContent>
            <SelectItem v-for="day in dayOptions" :key="day" :value="day">{{ day }}</SelectItem>
          </SelectContent>
        </Select>
      </label>

      <div class="grid gap-3 sm:grid-cols-2">
        <label class="block space-y-1.5">
          <span class="text-sm font-medium">{{ t("portfolioPlans.startDate") }}</span>
          <InvestmentPlanDatePicker
            v-model="form.startDate"
            :min-date="editing ? undefined : todayIso"
            :disabled="editing || props.busy"
          />
        </label>
        <label class="block space-y-1.5">
          <span class="text-sm font-medium">{{ t("portfolioPlans.endDate") }}</span>
          <InvestmentPlanDatePicker
            v-model="form.endDate"
            :min-date="form.startDate"
            :clearable="true"
            :disabled="props.busy"
            :placeholder="t('portfolioPlans.noEndDate')"
          />
        </label>
      </div>

      <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

      <div v-if="props.previews?.length || props.previewLoading" class="pt-3">
        <div class="mb-2 flex items-center justify-between">
          <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
            {{ t("portfolioPlans.preview") }}
          </span>
          <Loader2 v-if="props.previewLoading" class="size-4 animate-spin text-muted-foreground" />
        </div>
        <div v-if="props.previews?.length" class="flex flex-wrap gap-x-4 gap-y-1">
          <span
            v-for="item in props.previews"
            :key="item.scheduledAt"
            class="text-xs tabular-nums text-muted-foreground"
          >
            {{ new Date(item.scheduledAt).toLocaleString() }}
          </span>
        </div>
      </div>

      <div class="flex flex-wrap justify-end gap-2 pt-2">
        <Button type="button" variant="outline" :disabled="props.busy || props.previewLoading" @click="requestPreview">
          <Loader2 v-if="props.previewLoading" class="size-4 animate-spin" />
          <Eye v-else class="size-4" />
          {{ t("portfolioPlans.previewAction") }}
        </Button>
        <Button type="submit" :disabled="props.busy">
          <Loader2 v-if="props.busy" class="size-4 animate-spin" />
          <Save v-else class="size-4" />
          {{ editing ? t("common.save") : t("portfolioPlans.createAction") }}
        </Button>
      </div>
    </form>
  </section>
</template>
