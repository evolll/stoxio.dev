<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { CalendarPlus } from "lucide-vue-next";
import { portfolioApi } from "@/lib/services";
import type { InvestmentPlan, InvestmentPlanStatus } from "@/lib/types";
import { Button } from "@/components/ui/button";
import InvestmentPlanDialog from "@/components/portfolio/InvestmentPlanDialog.vue";
import InvestmentPlanList from "@/components/portfolio/InvestmentPlanList.vue";

const props = defineProps<{
    instrumentId: string;
    initialCurrency: string;
}>();

const { t } = useI18n();

const plans = ref<InvestmentPlan[]>([]);
const loading = shallowRef(false);
const busy = shallowRef(false);
const error = shallowRef("");
const editorOpen = shallowRef(false);
const editingPlan = shallowRef<InvestmentPlan | null>(null);

const currentPlans = computed(() => plans.value.filter((plan) => plan.status === "ACTIVE" || plan.status === "PAUSED"));

async function load() {
    loading.value = true;
    error.value = "";
    try {
        plans.value = (await portfolioApi.plans(props.instrumentId)) ?? [];
    } catch (cause) {
        plans.value = [];
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.loadFailed");
    } finally {
        loading.value = false;
    }
}

function openCreate() {
    editingPlan.value = null;
    editorOpen.value = true;
}

function openEdit(plan: InvestmentPlan) {
    editingPlan.value = plan;
    editorOpen.value = true;
}

function openPlan(planId: string) {
    const plan = currentPlans.value.find((item) => item.id === planId);
    if (plan) {
        openEdit(plan);
    }
}

function handleEditorOpen(open: boolean) {
    editorOpen.value = open;
    if (!open) {
        editingPlan.value = null;
    }
}

async function changeStatus(plan: InvestmentPlan, status: InvestmentPlanStatus) {
    if (status === "CANCELED" && !window.confirm(t("portfolioPlans.cancelConfirm"))) {
        return;
    }
    busy.value = true;
    error.value = "";
    try {
        await portfolioApi.setPlanStatus(plan.id, status);
        await load();
    } catch (cause) {
        error.value = cause instanceof Error ? cause.message : t("portfolioPlans.statusFailed");
    } finally {
        busy.value = false;
    }
}

function handleSaved() {
    void load();
}

watch(
    () => props.instrumentId,
    () => {
        void load();
    },
    { immediate: true },
);
</script>

<template>
  <section class="mt-8 border-t border-border/60 pt-6">
    <div class="flex flex-wrap items-end justify-between gap-3">
      <div>
        <p class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          {{ t("portfolioPlans.sectionLabel") }}
        </p>
        <h2 class="mt-1 text-lg font-semibold tracking-tight text-foreground">
          {{ t("portfolioPlans.currentPlans") }}
        </h2>
      </div>
      <Button type="button" variant="outline" size="sm" @click="openCreate">
        <CalendarPlus class="size-4" />
        {{ t("portfolioPlans.newPlan") }}
      </Button>
    </div>

    <p v-if="error" class="mt-3 text-sm text-destructive">{{ error }}</p>

    <InvestmentPlanList
      class="mt-3"
      :plans="currentPlans"
      :loading="loading"
      :busy="busy"
      :show-instrument="false"
      :always-show-actions="true"
      @select="openPlan"
      @edit="openEdit"
      @status="changeStatus"
    />

    <InvestmentPlanDialog
      :open="editorOpen"
      :instrument-id="props.instrumentId"
      :plan="editingPlan"
      :initial-currency="props.initialCurrency"
      @update:open="handleEditorOpen"
      @saved="handleSaved"
    />
  </section>
</template>
