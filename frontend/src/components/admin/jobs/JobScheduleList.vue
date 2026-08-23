<script setup lang="ts">
import { Loader2, Play } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import type { AdminJobScheduleVo } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";

const { schedules, launchingIds, updatingIds } = defineProps<{
    schedules: readonly AdminJobScheduleVo[];
    launchingIds: readonly string[];
    updatingIds: readonly string[];
}>();

const emit = defineEmits<{
    run: [scheduleId: string];
    setEnabled: [scheduleId: string, enabled: boolean];
}>();

const { t } = useI18n();

function formatTime(value: string | null): string {
    if (!value) {
        return t("admin.jobs.never");
    }
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function triggerLabel(schedule: AdminJobScheduleVo): string {
    const trigger = schedule.trigger;
    if (trigger.type === "CRON") {
        return `${trigger.cron ?? "-"} · ${trigger.zone ?? "-"}`;
    }
    if (trigger.type === "INTERVAL") {
        return t("admin.jobs.interval", { seconds: trigger.intervalSeconds ?? 0 });
    }
    if (trigger.type === "ONCE") {
        return formatTime(trigger.fireAt ?? null);
    }
    return trigger.eventType ?? trigger.eventKey ?? trigger.type;
}

function isLaunching(scheduleId: string): boolean {
    return launchingIds.includes(scheduleId);
}

function isUpdating(scheduleId: string): boolean {
    return updatingIds.includes(scheduleId);
}
</script>

<template>
  <div v-if="schedules.length" class="divide-y divide-border/40 border-y border-border/50">
    <div
      v-for="schedule in schedules"
      :key="schedule.id"
      class="grid gap-3 py-4 md:grid-cols-[minmax(0,1fr)_minmax(14rem,0.7fr)_auto] md:items-center"
      :class="schedule.jobKey === 'recommendation.refresh' ? 'bg-primary/[0.03]' : ''"
    >
      <div class="min-w-0 px-1">
        <div class="flex flex-wrap items-center gap-2">
          <span class="font-medium">{{ schedule.metadata.title || schedule.jobKey }}</span>
          <span class="text-xs text-muted-foreground">{{ t(`admin.jobs.scheduleStatus.${schedule.status}`) }}</span>
        </div>
        <div class="mt-1 truncate font-mono text-xs text-muted-foreground">{{ schedule.jobKey }}</div>
        <p v-if="schedule.metadata.description" class="mt-1 text-sm text-muted-foreground">
          {{ schedule.metadata.description }}
        </p>
      </div>

      <dl class="grid grid-cols-2 gap-x-4 gap-y-1 text-sm md:grid-cols-1">
        <div class="min-w-0">
          <dt class="text-xs text-muted-foreground">{{ t("admin.jobs.trigger") }}</dt>
          <dd class="truncate font-mono text-xs">{{ triggerLabel(schedule) }}</dd>
        </div>
        <div>
          <dt class="text-xs text-muted-foreground">{{ t("admin.jobs.lastRun") }}</dt>
          <dd class="tabular-nums">{{ formatTime(schedule.lastFiredAt) }}</dd>
        </div>
      </dl>

      <div class="flex items-center justify-between gap-4 md:justify-end">
        <label class="flex items-center gap-2 text-sm text-muted-foreground">
          <Checkbox
            :model-value="schedule.enabled"
            :disabled="isUpdating(schedule.id) || schedule.status === 'RUNNING'"
            @update:model-value="emit('setEnabled', schedule.id, $event === true)"
          />
          {{ t("admin.jobs.enabled") }}
        </label>
        <Button
          size="sm"
          :disabled="isLaunching(schedule.id) || schedule.status === 'RUNNING'"
          @click="emit('run', schedule.id)"
        >
          <Loader2 v-if="isLaunching(schedule.id)" class="size-4 animate-spin" />
          <Play v-else class="size-4" />
          {{ t("admin.jobs.run") }}
        </Button>
      </div>
    </div>
  </div>
  <p v-else class="py-10 text-center text-sm text-muted-foreground">{{ t("admin.jobs.noSchedules") }}</p>
</template>
