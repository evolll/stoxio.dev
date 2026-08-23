<script setup lang="ts">
import { useI18n } from "vue-i18n";
import { Loader2, RotateCcw } from "lucide-vue-next";
import type { AdminJobExecutionVo } from "@/lib/types";
import { Button } from "@/components/ui/button";

const { executions, retryingIds } = defineProps<{
    executions: readonly AdminJobExecutionVo[];
    retryingIds: readonly string[];
}>();

const emit = defineEmits<{
    retry: [executionId: string];
}>();

const { t } = useI18n();

function formatTime(value: string | null): string {
    if (!value) {
        return "-";
    }
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function statusClass(status: AdminJobExecutionVo["status"]): string {
    if (status === "SUCCEEDED") {
        return "text-emerald-600 dark:text-emerald-400";
    }
    if (status === "FAILED") {
        return "text-destructive";
    }
    if (status === "RUNNING") {
        return "text-primary";
    }
    return "text-muted-foreground";
}
</script>

<template>
  <div v-if="executions.length" class="divide-y divide-border/40 border-y border-border/50">
    <div
      v-for="execution in executions"
      :key="execution.id"
      class="grid gap-2 py-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center"
    >
      <div class="min-w-0">
        <div class="flex flex-wrap items-center gap-2">
          <span class="font-mono text-sm">{{ execution.jobKey }}</span>
          <span class="text-xs font-medium" :class="statusClass(execution.status)">
            {{ t(`admin.jobs.executionStatus.${execution.status}`) }}
          </span>
          <span class="text-xs text-muted-foreground">#{{ execution.attempt }}</span>
        </div>
        <p class="mt-1 truncate text-sm text-muted-foreground">
          {{ execution.result?.error?.message || execution.result?.summary || t("admin.jobs.noSummary") }}
        </p>
      </div>
      <div class="flex items-center justify-end gap-2 text-xs tabular-nums text-muted-foreground">
        <div class="sm:text-right">
          <div>{{ formatTime(execution.startedAt || execution.createdAt) }}</div>
          <div>{{ execution.triggerSource }}</div>
        </div>
        <Button
          v-if="execution.status === 'FAILED'"
          size="icon-sm"
          variant="ghost"
          :disabled="retryingIds.includes(execution.id)"
          :aria-label="t('admin.jobs.retry')"
          :title="t('admin.jobs.retry')"
          @click="emit('retry', execution.id)"
        >
          <Loader2 v-if="retryingIds.includes(execution.id)" class="size-3.5 animate-spin" />
          <RotateCcw v-else class="size-3.5" />
        </Button>
      </div>
    </div>
  </div>
  <p v-else class="py-10 text-center text-sm text-muted-foreground">{{ t("admin.jobs.noExecutions") }}</p>
</template>
