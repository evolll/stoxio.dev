<script setup lang="ts">
import { computed, onMounted, ref, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { ArrowLeft, Plus, RefreshCw } from "lucide-vue-next";
import { useRouter } from "vue-router";
import { Button } from "@/components/ui/button";
import InvestmentPlanExecutionList from "@/components/portfolio/InvestmentPlanExecutionList.vue";
import InvestmentPlanForm, { type InvestmentPlanFormValue } from "@/components/portfolio/InvestmentPlanForm.vue";
import InvestmentPlanList from "@/components/portfolio/InvestmentPlanList.vue";
import { portfolioApi } from "@/lib/services";
import { formatMoney } from "@/lib/format";
import { instrumentNameOrCode, splitInstrumentId } from "@/lib/instrument";
import { usePrefsStore } from "@/stores/prefs";
import type { InvestmentPlan, InvestmentPlanExecution, InvestmentPlanStatus } from "@/lib/types";

const { t } = useI18n();
const router = useRouter();
const prefs = usePrefsStore();

const plans = ref<InvestmentPlan[]>([]);
const executions = ref<InvestmentPlanExecution[]>([]);
const selectedPlanId = shallowRef<string | null>(null);
const editingPlan = ref<InvestmentPlan | null>(null);
const formVisible = shallowRef(false);
const loading = shallowRef(false);
const executionsLoading = shallowRef(false);
const busy = shallowRef(false);
const previewLoading = shallowRef(false);
const previews = ref<{ scheduledAt: string }[]>([]);
const error = shallowRef("");

const selectedPlan = computed(() => plans.value.find((plan) => plan.id === selectedPlanId.value) ?? null);
const formKey = computed(() => editingPlan.value?.id ?? "new");

async function loadPlans(preferredId?: string) {
    loading.value = true;
    error.value = "";
    try {
        const result = (await portfolioApi.plans()) ?? [];
        plans.value = result;
        const nextId =
            preferredId && result.some((plan) => plan.id === preferredId)
                ? preferredId
                : selectedPlanId.value && result.some((plan) => plan.id === selectedPlanId.value)
                  ? selectedPlanId.value
                  : (result[0]?.id ?? null);
        selectedPlanId.value = nextId;
        await loadExecutions(nextId);
    } catch (cause) {
        plans.value = [];
        executions.value = [];
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.loadFailed");
    } finally {
        loading.value = false;
    }
}

async function loadExecutions(planId: string | null) {
    if (!planId) {
        executions.value = [];
        return;
    }
    executionsLoading.value = true;
    try {
        executions.value = (await portfolioApi.planExecutions(planId)) ?? [];
    } catch {
        executions.value = [];
        error.value = t("portfolioPlans.executionLoadFailed");
    } finally {
        executionsLoading.value = false;
    }
}

function selectPlan(planId: string) {
    selectedPlanId.value = planId;
    void loadExecutions(planId);
}

function openCreate() {
    editingPlan.value = null;
    previews.value = [];
    formVisible.value = true;
}

function openEdit(plan: InvestmentPlan) {
    editingPlan.value = plan;
    previews.value = [];
    formVisible.value = true;
}

function closeForm() {
    formVisible.value = false;
    editingPlan.value = null;
    previews.value = [];
}

async function savePlan(value: InvestmentPlanFormValue) {
    busy.value = true;
    error.value = "";
    try {
        const plan = editingPlan.value
            ? await portfolioApi.updatePlan(editingPlan.value.id, {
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
        closeForm();
        await loadPlans(plan.id);
    } catch (cause) {
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.saveFailed");
    } finally {
        busy.value = false;
    }
}

async function previewPlan(value: InvestmentPlanFormValue) {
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

async function changeStatus(plan: InvestmentPlan, status: InvestmentPlanStatus) {
    if (status === "CANCELED" && !window.confirm(t("portfolioPlans.cancelConfirm"))) {
        return;
    }
    busy.value = true;
    error.value = "";
    try {
        const updated = await portfolioApi.setPlanStatus(plan.id, status);
        await loadPlans(updated.id);
    } catch (cause) {
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.statusFailed");
    } finally {
        busy.value = false;
    }
}

function frequencyText(plan: InvestmentPlan): string {
    const base = t(`portfolioPlans.frequencies.${plan.frequency}`);
    if (plan.frequency === "WEEKLY" && plan.weekday) {
        return `${base} · ${t(`portfolioPlans.weekdays.${plan.weekday}`)}`;
    }
    if (plan.frequency === "MONTHLY" && plan.dayOfMonth) {
        return `${base} · ${plan.dayOfMonth}`;
    }
    return base;
}

function dateTimeText(value: string | null): string {
    return value ? new Date(value).toLocaleString() : t("portfolioPlans.none");
}

function goBack() {
    router.push({ name: "portfolio" });
}

onMounted(() => {
    void loadPlans();
});
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div class="mx-auto max-w-7xl">
        <div class="mb-6 flex flex-wrap items-start justify-between gap-4">
          <div>
            <Button type="button" variant="ghost" size="sm" class="mb-2 -ml-2" @click="goBack">
              <ArrowLeft class="size-4" />
              {{ t("portfolioPlans.back") }}
            </Button>
            <h1 class="text-2xl font-semibold tracking-tight">{{ t("portfolioPlans.title") }}</h1>
            <p class="mt-1 text-sm text-muted-foreground">
              {{ t("portfolioPlans.count", { count: plans.length }) }}
            </p>
          </div>
          <div class="flex items-center gap-2">
            <Button type="button" variant="outline" size="sm" :disabled="loading" @click="loadPlans()">
              <RefreshCw class="size-4" :class="loading ? 'animate-spin' : ''" />
              {{ t("common.refresh") }}
            </Button>
            <Button type="button" size="sm" @click="openCreate">
              <Plus class="size-4" />
              {{ t("portfolioPlans.newPlan") }}
            </Button>
          </div>
        </div>

        <p v-if="error" class="mb-4 text-sm text-destructive">{{ error }}</p>

        <div class="grid gap-8 lg:grid-cols-[minmax(0,1.15fr)_minmax(22rem,0.85fr)]">
          <InvestmentPlanList
            :plans="plans"
            :selected-id="selectedPlanId"
            :loading="loading"
            :busy="busy"
            @select="selectPlan"
            @edit="openEdit"
            @status="changeStatus"
          />

          <div class="border-t border-border/60 pt-6 lg:border-l lg:border-t-0 lg:pl-8 lg:pt-0">
            <InvestmentPlanForm
              v-if="formVisible"
              :key="formKey"
              :plan="editingPlan"
              :initial-currency="prefs.displayCurrency"
              :busy="busy"
              :preview-loading="previewLoading"
              :previews="previews"
              @submit="savePlan"
              @preview="previewPlan"
              @cancel="closeForm"
            />

            <section v-else-if="selectedPlan" class="pb-6">
              <div class="mb-5 flex items-start justify-between gap-3">
                <div>
                  <p class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                    {{ t("portfolioPlans.details") }}
                  </p>
                  <h2 class="mt-1 text-lg font-semibold tracking-tight">
                    {{ instrumentNameOrCode(selectedPlan.instrumentId, selectedPlan.name) }}
                  </h2>
                  <p class="mt-1 font-mono text-xs text-muted-foreground">
                    {{ splitInstrumentId(selectedPlan.instrumentId).code }}
                  </p>
                </div>
                <Button
                  v-if="selectedPlan.status === 'ACTIVE' || selectedPlan.status === 'PAUSED'"
                  type="button"
                  variant="outline"
                  size="sm"
                  @click="openEdit(selectedPlan)"
                >
                  {{ t("portfolioPlans.edit") }}
                </Button>
              </div>

              <dl class="grid grid-cols-2 gap-x-4 gap-y-5 py-1 text-sm">
                <div>
                  <dt class="text-xs text-muted-foreground">{{ t("portfolioPlans.amount") }}</dt>
                  <dd class="mt-1 font-medium tabular-nums">{{ formatMoney(selectedPlan.amount) }}</dd>
                </div>
                <div>
                  <dt class="text-xs text-muted-foreground">{{ t("portfolioPlans.frequency") }}</dt>
                  <dd class="mt-1 font-medium">{{ frequencyText(selectedPlan) }}</dd>
                </div>
                <div>
                  <dt class="text-xs text-muted-foreground">{{ t("portfolioPlans.executionTime") }}</dt>
                  <dd class="mt-1 font-medium tabular-nums">{{ selectedPlan.executionTime.slice(0, 5) }}</dd>
                </div>
                <div>
                  <dt class="text-xs text-muted-foreground">{{ t("portfolioPlans.next") }}</dt>
                  <dd class="mt-1 font-medium tabular-nums">{{ dateTimeText(selectedPlan.nextExecutionAt) }}</dd>
                </div>
                <div>
                  <dt class="text-xs text-muted-foreground">{{ t("portfolioPlans.startDate") }}</dt>
                  <dd class="mt-1 font-medium tabular-nums">{{ selectedPlan.startDate }}</dd>
                </div>
                <div>
                  <dt class="text-xs text-muted-foreground">{{ t("portfolioPlans.endDate") }}</dt>
                  <dd class="mt-1 font-medium tabular-nums">
                    {{ selectedPlan.endDate || t("portfolioPlans.noEndDate") }}
                  </dd>
                </div>
              </dl>

              <div class="mt-6">
                <div class="mb-2 flex items-center justify-between">
                  <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                    {{ t("portfolioPlans.executions") }}
                  </span>
                  <span class="text-xs tabular-nums text-muted-foreground">{{ executions.length }}</span>
                </div>
                <InvestmentPlanExecutionList :executions="executions" :loading="executionsLoading" />
              </div>
            </section>

            <section v-else class="text-sm text-muted-foreground">
              {{ t("portfolioPlans.selectHint") }}
            </section>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>
