<script setup lang="ts">
import { computed, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Dialog, DialogDescription, DialogHeader, DialogScrollContent, DialogTitle } from "@/components/ui/dialog";
import InvestmentPlanForm, { type InvestmentPlanFormValue } from "@/components/portfolio/InvestmentPlanForm.vue";
import { portfolioApi } from "@/lib/services";
import type { InvestmentPlan, InvestmentPlanPreview } from "@/lib/types";

const props = withDefaults(
    defineProps<{
        open: boolean;
        instrumentId?: string;
        plan?: InvestmentPlan | null;
        initialCurrency: string;
    }>(),
    {
        instrumentId: "",
        plan: null,
    },
);

const emit = defineEmits<{
    "update:open": [open: boolean];
    saved: [plan: InvestmentPlan];
}>();

const { t } = useI18n();
const busy = shallowRef(false);
const previewLoading = shallowRef(false);
const previews = shallowRef<InvestmentPlanPreview[]>([]);
const error = shallowRef("");

const formKey = computed(() => `${props.plan?.id ?? "new"}:${props.instrumentId}`);
const title = computed(() => (props.plan ? t("portfolioPlans.editTitle") : t("portfolioPlans.createTitle")));

watch(
    () => props.open,
    (open) => {
        if (open) {
            error.value = "";
            previews.value = [];
        }
    },
);

function handleOpenChange(open: boolean) {
    if (!open && busy.value) {
        return;
    }
    emit("update:open", open);
}

function close() {
    handleOpenChange(false);
}

async function save(value: InvestmentPlanFormValue) {
    busy.value = true;
    error.value = "";
    try {
        const plan = props.plan
            ? await portfolioApi.updatePlan(props.plan.id, {
                  amount: value.amount,
                  currency: value.currency,
                  frequency: value.frequency,
                  weekday: value.weekday,
                  dayOfMonth: value.dayOfMonth,
                  executionTime: value.executionTime,
                  endDate: value.endDate,
              })
            : await portfolioApi.createPlan({
                  instrumentId: value.instrumentId,
                  amount: value.amount,
                  currency: value.currency,
                  frequency: value.frequency,
                  weekday: value.weekday,
                  dayOfMonth: value.dayOfMonth,
                  executionTime: value.executionTime,
                  startDate: value.startDate,
                  endDate: value.endDate,
              });
        emit("saved", plan);
        emit("update:open", false);
    } catch (cause) {
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.saveFailed");
    } finally {
        busy.value = false;
    }
}

async function preview(value: InvestmentPlanFormValue) {
    previewLoading.value = true;
    error.value = "";
    try {
        previews.value =
            (await portfolioApi.planPreview({
                instrumentId: value.instrumentId,
                amount: value.amount,
                currency: value.currency,
                frequency: value.frequency,
                weekday: value.weekday,
                dayOfMonth: value.dayOfMonth,
                executionTime: value.executionTime,
                startDate: value.startDate,
                limit: 5,
            })) ?? [];
    } catch (cause) {
        previews.value = [];
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.previewFailed");
    } finally {
        previewLoading.value = false;
    }
}
</script>

<template>
  <Dialog :open="props.open" @update:open="handleOpenChange">
    <DialogScrollContent
      class="max-h-[calc(100dvh-1rem)] w-[calc(100%-1rem)] max-w-2xl overflow-y-auto p-4 sm:max-h-[calc(100dvh-2rem)] sm:w-full sm:p-6"
    >
      <DialogHeader class="sr-only">
        <DialogTitle>{{ title }}</DialogTitle>
        <DialogDescription>{{ t("portfolioPlans.dialogDescription") }}</DialogDescription>
      </DialogHeader>

      <InvestmentPlanForm
        :key="formKey"
        :plan="props.plan"
        :initial-instrument-id="props.plan?.instrumentId ?? props.instrumentId"
        :initial-currency="props.initialCurrency"
        :lock-instrument="Boolean(props.plan || props.instrumentId)"
        :show-cancel-button="false"
        :compact="true"
        :busy="busy"
        :preview-loading="previewLoading"
        :previews="previews"
        @submit="save"
        @preview="preview"
        @cancel="close"
      />
      <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
    </DialogScrollContent>
  </Dialog>
</template>
