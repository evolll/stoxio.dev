<script setup lang="ts">
import { useI18n } from "vue-i18n";
import { Pause, Pencil, Play, X } from "lucide-vue-next";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { formatMoney } from "@/lib/format";
import { instrumentNameOrCode, splitInstrumentId } from "@/lib/instrument";
import type { InvestmentPlan, InvestmentPlanStatus } from "@/lib/types";

const props = withDefaults(
    defineProps<{
        plans: InvestmentPlan[];
        selectedId?: string | null;
        loading?: boolean;
        busy?: boolean;
        showInstrument?: boolean;
        alwaysShowActions?: boolean;
    }>(),
    {
        selectedId: null,
        loading: false,
        busy: false,
        showInstrument: true,
        alwaysShowActions: false,
    },
);

const emit = defineEmits<{
    select: [planId: string];
    edit: [plan: InvestmentPlan];
    status: [plan: InvestmentPlan, status: InvestmentPlanStatus];
}>();

const { t } = useI18n();

function frequencyText(frequency: InvestmentPlan["frequency"]): string {
    return t(`portfolioPlans.frequencies.${frequency}`);
}

function statusText(status: InvestmentPlanStatus): string {
    return t(`portfolioPlans.statuses.${status}`);
}

function instrumentCode(instrumentId: string): string {
    return splitInstrumentId(instrumentId).code;
}

function scheduleText(plan: InvestmentPlan): string {
    if (plan.frequency === "WEEKLY" && plan.weekday) {
        return `${frequencyText(plan.frequency)} · ${t(`portfolioPlans.weekdays.${plan.weekday}`)}`;
    }
    if (plan.frequency === "MONTHLY" && plan.dayOfMonth) {
        return `${frequencyText(plan.frequency)} · ${plan.dayOfMonth}`;
    }
    return frequencyText(plan.frequency);
}

function dateTimeText(value: string | null): string {
    return value ? new Date(value).toLocaleString() : t("portfolioPlans.none");
}

function statusClass(status: InvestmentPlanStatus): string {
    return {
        ACTIVE: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
        PAUSED: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
        CANCELED: "border-muted bg-muted text-muted-foreground",
        COMPLETED: "border-sky-500/30 bg-sky-500/10 text-sky-700 dark:text-sky-300",
    }[status];
}
</script>

<template>
  <section>
    <div v-if="props.loading && !props.plans.length" class="space-y-2">
      <div v-for="index in 4" :key="index" class="h-24 skeleton rounded-lg" />
    </div>
    <div v-else-if="props.plans.length" class="space-y-1">
      <article
        v-for="plan in props.plans"
        :key="plan.id"
        class="group row-hover flex cursor-pointer items-start gap-3 rounded-lg px-3 py-4 sm:px-4"
        :class="plan.id === props.selectedId ? 'bg-muted/40' : ''"
        @click="emit('select', plan.id)"
      >
        <div class="min-w-0 flex-1">
          <div class="flex flex-wrap items-center gap-2">
            <div class="min-w-0">
              <div class="truncate font-medium text-foreground">
                {{ instrumentNameOrCode(plan.instrumentId, plan.name) }}
              </div>
              <div class="truncate font-mono text-[10px] text-muted-foreground">
                {{ instrumentCode(plan.instrumentId) }}
              </div>
            </div>
            <span v-if="props.showInstrument" class="text-xs text-muted-foreground">{{ plan.instrumentId }}</span>
            <Badge variant="outline" class="text-[10px]" :class="statusClass(plan.status)">
              {{ statusText(plan.status) }}
            </Badge>
          </div>
          <div class="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted-foreground">
            <span>{{ formatMoney(plan.amount) }}</span>
            <span>{{ scheduleText(plan) }} · {{ plan.executionTime.slice(0, 5) }}</span>
            <span>{{ t("portfolioPlans.next") }} {{ dateTimeText(plan.nextExecutionAt) }}</span>
          </div>
          <div class="mt-1 text-xs text-muted-foreground">
            {{ t("portfolioPlans.invested") }} {{ formatMoney(plan.investedAmount) }}
          </div>
        </div>
        <div
          class="flex shrink-0 items-center gap-0.5"
          :class="
            props.alwaysShowActions ? '' : 'opacity-100 sm:opacity-0 sm:transition-opacity sm:group-hover:opacity-100'
          "
        >
          <Button
            v-if="plan.status === 'ACTIVE'"
            type="button"
            variant="ghost"
            size="icon-sm"
            class="size-9"
            :disabled="props.busy"
            :aria-label="t('portfolioPlans.pause')"
            :title="t('portfolioPlans.pause')"
            @click.stop="emit('status', plan, 'PAUSED')"
          >
            <Pause class="size-4" />
          </Button>
          <Button
            v-if="plan.status === 'PAUSED'"
            type="button"
            variant="ghost"
            size="icon-sm"
            class="size-9"
            :disabled="props.busy"
            :aria-label="t('portfolioPlans.resume')"
            :title="t('portfolioPlans.resume')"
            @click.stop="emit('status', plan, 'ACTIVE')"
          >
            <Play class="size-4" />
          </Button>
          <Button
            v-if="plan.status === 'ACTIVE' || plan.status === 'PAUSED'"
            type="button"
            variant="ghost"
            size="icon-sm"
            class="size-9 text-destructive hover:text-destructive"
            :disabled="props.busy"
            :aria-label="t('portfolioPlans.cancel')"
            :title="t('portfolioPlans.cancel')"
            @click.stop="emit('status', plan, 'CANCELED')"
          >
            <X class="size-4" />
          </Button>
          <Button
            v-if="plan.status === 'ACTIVE' || plan.status === 'PAUSED'"
            type="button"
            variant="ghost"
            size="icon-sm"
            class="size-9"
            :disabled="props.busy"
            :aria-label="t('portfolioPlans.edit')"
            :title="t('portfolioPlans.edit')"
            @click.stop="emit('edit', plan)"
          >
            <Pencil class="size-4" />
          </Button>
        </div>
      </article>
    </div>
    <div v-else class="bg-muted/20 px-4 py-12 text-center text-sm text-muted-foreground">
      {{ t("portfolioPlans.empty") }}
    </div>
  </section>
</template>
