<script setup lang="ts">
// The scheduled-task list shown in the left sidebar on the /tasks route. Sibling to ConversationList:
// rows show the task title, a kind badge ([AI]/[提醒]/[预警]), its schedule, with an enable toggle.
// Selecting a row raises `select`; the parent shows its detail in the center column.
import { computed, type Component } from "vue";
import { useI18n } from "vue-i18n";
import { CalendarClock, Bot, Bell, TrendingUp, Plus } from "lucide-vue-next";
import type { ScheduledTaskVo } from "@/lib/types";

const props = defineProps<{
    tasks: ScheduledTaskVo[];
    activeId?: string;
    loading?: boolean;
}>();

const emit = defineEmits<{
    select: [id: string];
    toggle: [id: string, enabled: boolean];
    newTask: [];
}>();

const { t } = useI18n();

// The visible "kind" of a task combines its action and trigger: an agent run is [AI]; a static notify
// on a price-cross trigger is a [预警]; otherwise a plain [提醒].
function kindOf(task: ScheduledTaskVo): { label: string; icon: Component } {
    if (task.action.type === "AGENT_RUN") {
        return { label: t("schedule.kindAgent"), icon: Bot };
    }
    if (task.trigger.type === "EVENT") {
        return { label: t("schedule.kindAlert"), icon: TrendingUp };
    }
    return { label: t("schedule.kindReminder"), icon: Bell };
}

// A compact human description of when a task fires, for the list row.
function scheduleSummary(task: ScheduledTaskVo): string {
    switch (task.trigger.type) {
        case "CRON":
            return task.trigger.cron ?? "cron";
        case "ONCE":
            return task.trigger.fireAt ? new Date(task.trigger.fireAt).toLocaleString() : t("schedule.once");
        case "INTERVAL":
            return t("schedule.everyN", { n: task.trigger.intervalSeconds ?? 0 });
        case "EVENT":
            return `${task.trigger.instrumentId ?? ""} ${task.trigger.comparator === "GTE" ? "≥" : "≤"} ${task.trigger.threshold ?? ""}`;
        default:
            return "";
    }
}

const hasTasks = computed(() => props.tasks.length > 0);
</script>

<template>
  <div class="flex min-h-0 min-w-0 flex-1 flex-col">
    <div class="flex items-center justify-between px-3 py-3">
      <span class="text-sm font-semibold text-foreground">{{ t("schedule.tasksTitle") }}</span>
      <button
        class="hover-surface flex size-7 items-center justify-center rounded-lg text-muted-foreground transition-colors"
        :title="t('schedule.newTask')"
        @click="emit('newTask')"
      >
        <Plus class="size-4" />
      </button>
    </div>

    <div class="min-h-0 flex-1 overflow-y-auto px-2 pb-4">
      <p v-if="loading" class="px-2 py-6 text-center text-xs text-muted-foreground">
        {{ t("common.loading") }}
      </p>
      <div v-else-if="!hasTasks" class="flex flex-col items-center gap-2 px-2 py-10 text-center">
        <CalendarClock class="size-8 text-muted-foreground/50" />
        <p class="text-xs text-muted-foreground">{{ t("schedule.empty") }}</p>
      </div>
      <ul v-else class="space-y-1">
        <li v-for="task in tasks" :key="task.id">
          <div
            class="group flex w-full cursor-pointer items-start gap-2 rounded-lg px-2 py-2 transition-colors"
            :class="task.id === activeId ? 'bg-accent' : 'hover:bg-accent/60'"
            @click="emit('select', task.id)"
          >
            <component :is="kindOf(task).icon" class="mt-0.5 size-4 shrink-0 text-muted-foreground" />
            <div class="min-w-0 flex-1">
              <p class="truncate text-sm font-medium text-foreground">{{ task.title }}</p>
              <p class="mt-0.5 flex items-center gap-1.5 text-[11px] text-muted-foreground">
                <span class="rounded bg-muted px-1 py-0.5 font-medium">{{ kindOf(task).label }}</span>
                <span class="truncate">{{ scheduleSummary(task) }}</span>
              </p>
            </div>
            <!-- Enable toggle: a small pill, since the project has no Switch primitive. -->
            <button
              type="button"
              class="mt-0.5 shrink-0 rounded-full px-2 py-0.5 text-[10px] font-medium transition-colors"
              :class="task.enabled ? 'bg-primary/15 text-primary' : 'bg-muted text-muted-foreground'"
              @click.stop="emit('toggle', task.id, !task.enabled)"
            >
              {{ task.enabled ? t("schedule.on") : t("schedule.off") }}
            </button>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>
