<script setup lang="ts">
// The center-column detail of a selected task. Decision A: an AGENT_RUN task offers to open its
// conversation thread (where each run's full answer lives and the user can keep chatting); a
// STATIC_NOTIFY / price-alert task shows its fixed message and trigger. Both show schedule, status,
// run count, and a delete action.
import { useI18n } from "vue-i18n";
import { MessageSquare, Trash2 } from "lucide-vue-next";
import type { ScheduledTaskVo } from "@/lib/types";

const props = defineProps<{
    task: ScheduledTaskVo;
}>();

const emit = defineEmits<{
    delete: [id: string];
    openThread: [conversationId: string];
}>();

const { t } = useI18n();

function scheduleSummary(task: ScheduledTaskVo): string {
    switch (task.trigger.type) {
        case "CRON":
            return `${t("schedule.triggerCron")}: ${task.trigger.cron ?? ""}`;
        case "ONCE":
            return `${t("schedule.triggerOnce")}: ${task.trigger.fireAt ? new Date(task.trigger.fireAt).toLocaleString() : ""}`;
        case "INTERVAL":
            return t("schedule.everyN", { n: task.trigger.intervalSeconds ?? 0 });
        case "EVENT":
            if (task.trigger.eventCondition) {
                const condition = task.trigger.eventCondition;
                const comparator = condition.comparator === "GTE" ? "≥" : "≤";
                const subject = task.trigger.instrumentId ?? t("schedule.portfolioSubject");
                return `${condition.metric}: ${subject} ${comparator} ${condition.threshold}`;
            }
            return `${t("schedule.triggerPrice")}: ${task.trigger.instrumentId ?? ""} ${task.trigger.comparator === "GTE" ? "≥" : "≤"} ${task.trigger.threshold ?? ""}`;
        default:
            return "";
    }
}

function fmt(instant: string | null): string {
    return instant ? new Date(instant).toLocaleString() : "—";
}
</script>

<template>
  <div class="mx-auto w-full max-w-2xl">
    <div class="flex items-start justify-between gap-4">
      <div class="min-w-0">
        <h1 class="truncate text-xl font-semibold text-foreground">{{ task.title }}</h1>
        <p class="mt-1 text-xs text-muted-foreground">
          {{ task.action.type === "AGENT_RUN" ? t("schedule.kindAgent") : t("schedule.kindReminder") }}
          · {{ t(`schedule.status.${task.status}`) }}
        </p>
      </div>
      <button
        class="hover-surface flex items-center gap-1.5 rounded-lg border border-border/60 px-3 py-1.5 text-xs font-medium text-destructive transition-colors"
        @click="emit('delete', task.id)"
      >
        <Trash2 class="size-3.5" />
        {{ t("schedule.delete") }}
      </button>
    </div>

    <!-- Schedule + lifecycle facts. -->
    <div class="mt-5 grid grid-cols-2 gap-3">
      <div class="rounded-lg border border-border/60 p-3">
        <p class="text-[11px] text-muted-foreground">{{ t("schedule.scheduleLabel") }}</p>
        <p class="mt-1 text-sm font-medium text-foreground">{{ scheduleSummary(task) }}</p>
      </div>
      <div class="rounded-lg border border-border/60 p-3">
        <p class="text-[11px] text-muted-foreground">{{ t("schedule.nextFire") }}</p>
        <p class="mt-1 text-sm font-medium text-foreground">{{ fmt(task.nextFireAt) }}</p>
      </div>
      <div class="rounded-lg border border-border/60 p-3">
        <p class="text-[11px] text-muted-foreground">{{ t("schedule.lastFire") }}</p>
        <p class="mt-1 text-sm font-medium text-foreground">{{ fmt(task.lastFiredAt) }}</p>
      </div>
      <div class="rounded-lg border border-border/60 p-3">
        <p class="text-[11px] text-muted-foreground">{{ t("schedule.runCount") }}</p>
        <p class="mt-1 text-sm font-medium text-foreground">{{ task.runCount }}</p>
      </div>
      <div class="rounded-lg border border-border/60 p-3">
        <p class="text-[11px] text-muted-foreground">{{ t("schedule.deliveryLabel") }}</p>
        <p class="mt-1 text-sm font-medium text-foreground">
          {{
            task.delivery.channels.includes("EMAIL") ? t("schedule.deliveryInAppAndEmail") : t("schedule.deliveryInApp")
          }}
        </p>
      </div>
    </div>

    <!-- AGENT_RUN: the instruction + a link into the conversation thread. -->
    <div v-if="task.action.type === 'AGENT_RUN'" class="mt-5">
      <p class="text-[11px] text-muted-foreground">{{ t("schedule.instructionLabel") }}</p>
      <p class="mt-1 rounded-lg border border-border/60 p-3 text-sm text-foreground">
        {{ task.action.instruction }}
      </p>
      <button
        v-if="task.conversationId"
        class="mt-3 flex items-center gap-1.5 rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-opacity hover:opacity-90"
        @click="emit('openThread', task.conversationId)"
      >
        <MessageSquare class="size-4" />
        {{ t("schedule.openThread") }}
      </button>
    </div>

    <!-- STATIC_NOTIFY: the fixed message that is pushed. -->
    <div v-else class="mt-5">
      <p class="text-[11px] text-muted-foreground">{{ t("schedule.messageLabel") }}</p>
      <p class="mt-1 rounded-lg border border-border/60 p-3 text-sm text-foreground">
        {{ task.action.body }}
      </p>
    </div>
  </div>
</template>
