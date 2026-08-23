<script setup lang="ts">
import { onMounted, ref, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { ArrowUpRight, Plus } from "lucide-vue-next";
import { portfolioApi } from "@/lib/services";
import type { InvestmentPlan, InvestmentPlanStatus } from "@/lib/types";
import { Button } from "@/components/ui/button";
import InvestmentPlanDialog from "@/components/portfolio/InvestmentPlanDialog.vue";
import InvestmentPlanList from "@/components/portfolio/InvestmentPlanList.vue";

const props = defineProps<{
    initialCurrency: string;
}>();

const { t } = useI18n();
const router = useRouter();
const plans = ref<InvestmentPlan[]>([]);
const loading = shallowRef(false);
const busy = shallowRef(false);
const error = shallowRef("");
const editorOpen = shallowRef(false);
const editingPlan = shallowRef<InvestmentPlan | null>(null);

async function load() {
    loading.value = true;
    error.value = "";
    try {
        plans.value = (await portfolioApi.plans()) ?? [];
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

function openPlanDetails() {
    router.push({ name: "portfolio-plans" });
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

onMounted(() => {
    void load();
});
</script>

<template>
  <section class="mb-8 border-t border-border/60 pt-6">
    <div class="mb-2 flex flex-wrap items-end justify-between gap-3">
      <div>
        <p class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          {{ t("portfolioPlans.sectionLabel") }}
        </p>
        <h2 class="mt-1 text-lg font-semibold tracking-tight text-foreground">
          {{ t("portfolioPlans.sectionTitle") }}
        </h2>
      </div>
      <div class="flex items-center gap-1">
        <Button type="button" variant="ghost" size="sm" @click="openPlanDetails">
          <ArrowUpRight class="size-4" />
          {{ t("portfolioPlans.managePlans") }}
        </Button>
        <Button type="button" size="sm" @click="openCreate">
          <Plus class="size-4" />
          {{ t("portfolioPlans.newPlan") }}
        </Button>
      </div>
    </div>

    <p v-if="error" class="mb-3 text-sm text-destructive">{{ error }}</p>

    <InvestmentPlanList
      :plans="plans"
      :loading="loading"
      :busy="busy"
      @select="openPlanDetails"
      @edit="openEdit"
      @status="changeStatus"
    />

    <InvestmentPlanDialog
      :open="editorOpen"
      :plan="editingPlan"
      :initial-currency="props.initialCurrency"
      @update:open="handleEditorOpen"
      @saved="handleSaved"
    />
  </section>
</template>
