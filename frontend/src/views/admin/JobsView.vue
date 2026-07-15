<script setup lang="ts">
import {Loader2, RefreshCw} from 'lucide-vue-next'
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
  loading,
  error,
  load,
  run,
  setEnabled,
} = useAdminJobs()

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
      </section>

      <section>
        <h2 class="mb-3 text-base font-semibold">{{ t('admin.jobs.executions') }}</h2>
        <JobExecutionList :executions="executions" />
      </section>
    </template>
  </div>
</template>
