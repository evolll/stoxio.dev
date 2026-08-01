<script setup lang="ts">
import {ChevronLeft, ChevronRight, Loader2, RefreshCw} from 'lucide-vue-next'
import {toast} from 'vue-sonner'
import {useI18n} from 'vue-i18n'
import {useAdminJobs} from '@/composables/useAdminJobs'
import JobExecutionList from '@/components/admin/jobs/JobExecutionList.vue'
import JobScheduleList from '@/components/admin/jobs/JobScheduleList.vue'
import {Button} from '@/components/ui/button'

const {t} = useI18n()
const {
  schedules,
  executions,
  launchingIds,
  updatingIds,
  retryingIds,
  loading,
  error,
  schedulePage,
  scheduleTotal,
  scheduleTotalPages,
  executionPage,
  executionTotal,
  executionTotalPages,
  load,
  run,
  setEnabled,
  retry,
  previousSchedulePage,
  nextSchedulePage,
  previousExecutionPage,
  nextExecutionPage,
} = useAdminJobs()

const PAGE_SIZE = 25

async function runSchedule(scheduleId: string) {
  try {
    await run(scheduleId)
    toast.success(t('admin.jobs.queued'))
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.jobs.runFailed'))
  }
}

async function updateEnabled(scheduleId: string, enabled: boolean) {
  try {
    await setEnabled(scheduleId, enabled)
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.jobs.updateFailed'))
  }
}

async function retryExecution(executionId: string) {
  try {
    await retry(executionId)
    toast.success(t('admin.jobs.queued'))
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.jobs.retryFailed'))
  }
}
</script>

<template>
  <div class="space-y-8">
    <div class="flex items-center justify-end">
      <Button variant="outline" size="sm" :disabled="loading" @click="load()">
        <RefreshCw class="size-4" />
        {{ t('common.refresh') }}
      </Button>
    </div>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <template v-else>
      <section>
        <h2 class="mb-3 text-base font-semibold">{{ t('admin.jobs.schedules') }}</h2>
        <JobScheduleList
          :schedules="schedules"
          :launching-ids="launchingIds"
          :updating-ids="updatingIds"
          @run="runSchedule"
          @set-enabled="updateEnabled"
        />
        <div v-if="scheduleTotalPages > 1" class="mt-3 flex items-center justify-between">
          <span class="text-xs tabular-nums text-muted-foreground">
            {{ schedulePage * PAGE_SIZE + 1 }}-{{ Math.min((schedulePage + 1) * PAGE_SIZE, scheduleTotal) }} / {{ scheduleTotal }}
          </span>
          <div class="flex gap-1">
            <Button
              size="icon-sm"
              variant="outline"
              :disabled="schedulePage <= 0 || loading"
              :aria-label="t('common.previousPage')"
              :title="t('common.previousPage')"
              @click="previousSchedulePage"
            >
              <ChevronLeft class="size-3.5" />
            </Button>
            <Button
              size="icon-sm"
              variant="outline"
              :disabled="schedulePage >= scheduleTotalPages - 1 || loading"
              :aria-label="t('common.nextPage')"
              :title="t('common.nextPage')"
              @click="nextSchedulePage"
            >
              <ChevronRight class="size-3.5" />
            </Button>
          </div>
        </div>
      </section>

      <section>
        <h2 class="mb-3 text-base font-semibold">{{ t('admin.jobs.executions') }}</h2>
        <JobExecutionList
          :executions="executions"
          :retrying-ids="retryingIds"
          @retry="retryExecution"
        />
        <div v-if="executionTotalPages > 1" class="mt-3 flex items-center justify-between">
          <span class="text-xs tabular-nums text-muted-foreground">
            {{ executionPage * PAGE_SIZE + 1 }}-{{ Math.min((executionPage + 1) * PAGE_SIZE, executionTotal) }} / {{ executionTotal }}
          </span>
          <div class="flex gap-1">
            <Button
              size="icon-sm"
              variant="outline"
              :disabled="executionPage <= 0 || loading"
              :aria-label="t('common.previousPage')"
              :title="t('common.previousPage')"
              @click="previousExecutionPage"
            >
              <ChevronLeft class="size-3.5" />
            </Button>
            <Button
              size="icon-sm"
              variant="outline"
              :disabled="executionPage >= executionTotalPages - 1 || loading"
              :aria-label="t('common.nextPage')"
              :title="t('common.nextPage')"
              @click="nextExecutionPage"
            >
              <ChevronRight class="size-3.5" />
            </Button>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
