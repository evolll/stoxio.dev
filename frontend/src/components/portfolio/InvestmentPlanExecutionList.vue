<script setup lang="ts">
import { useI18n } from "vue-i18n";
import { Badge } from "@/components/ui/badge";
import type { InvestmentPlanExecution, InvestmentPlanExecutionStatus } from "@/lib/types";
import { formatMoney } from "@/lib/format";

const props = withDefaults(
    defineProps<{
        executions: InvestmentPlanExecution[];
        loading?: boolean;
    }>(),
    {
        loading: false,
    },
);

const { t } = useI18n();

function statusText(status: InvestmentPlanExecutionStatus): string {
    return t(`portfolioPlans.executionStatuses.${status}`);
}

function statusClass(status: InvestmentPlanExecutionStatus): string {
    return {
        PENDING: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
        CREATED: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
        FAILED: "border-destructive/30 bg-destructive/10 text-destructive",
    }[status];
}

function dateTimeText(value: string): string {
    return new Date(value).toLocaleString();
}
</script>

<template>
  <div>
    <div v-if="props.loading" class="space-y-2">
      <div v-for="index in 3" :key="index" class="h-16 skeleton rounded-lg" />
    </div>
    <div v-else-if="props.executions.length" class="space-y-1">
      <div
        v-for="execution in props.executions"
        :key="execution.id"
        class="px-3 py-3 transition-colors hover:bg-muted/20 sm:px-4"
      >
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span class="text-sm tabular-nums text-foreground">{{ dateTimeText(execution.scheduledAt) }}</span>
          <Badge variant="outline" class="text-[10px]" :class="statusClass(execution.status)">
            {{ statusText(execution.status) }}
          </Badge>
        </div>
        <div class="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted-foreground">
          <span>{{ formatMoney(execution.ruleSnapshot.amount) }}</span>
          <span v-if="execution.tradeId">{{ t("portfolioPlans.trade") }} {{ execution.tradeId }}</span>
          <span v-if="execution.failureReason" class="text-destructive">
            {{ t(`portfolioPlans.failureReasons.${execution.failureReason}`) }}
          </span>
        </div>
      </div>
    </div>
    <p v-else class="bg-muted/20 px-4 py-8 text-center text-sm text-muted-foreground">
      {{ t("portfolioPlans.noExecutions") }}
    </p>
  </div>
</template>
