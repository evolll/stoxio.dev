import {onMounted, onScopeDispose, readonly, ref, shallowRef} from 'vue'
import {adminApi} from '@/lib/services'
import type {AdminJobExecutionVo, AdminJobScheduleVo} from '@/lib/types'

const REFRESH_INTERVAL_MS = 5000

export function useAdminJobs() {
  const schedules = ref<AdminJobScheduleVo[]>([])
  const executions = ref<AdminJobExecutionVo[]>([])
  const launchingIds = ref<string[]>([])
  const updatingIds = ref<string[]>([])
  const loading = shallowRef(true)
  const error = shallowRef('')
  let refreshTimer: ReturnType<typeof setInterval> | null = null

  async function load(silent = false) {
    if (!silent) {
      loading.value = true
    }
    try {
      const [schedulePage, executionPage] = await Promise.all([
        adminApi.jobSchedules(),
        adminApi.jobExecutions(),
      ])
      schedules.value = schedulePage.content
      executions.value = executionPage.content
      error.value = ''
    } catch (cause) {
      if (!silent) {
        error.value = cause instanceof Error ? cause.message : String(cause)
      }
    } finally {
      if (!silent) {
        loading.value = false
      }
    }
  }

  async function run(scheduleId: string) {
    launchingIds.value = [...launchingIds.value, scheduleId]
    try {
      await adminApi.runJobScheduleInBackground(scheduleId)
      await load(true)
    } finally {
      launchingIds.value = launchingIds.value.filter((id) => id !== scheduleId)
    }
  }

  async function setEnabled(scheduleId: string, enabled: boolean) {
    updatingIds.value = [...updatingIds.value, scheduleId]
    try {
      const updated = await adminApi.setJobScheduleEnabled(scheduleId, enabled)
      schedules.value = schedules.value.map((schedule) => schedule.id === scheduleId ? updated : schedule)
    } finally {
      updatingIds.value = updatingIds.value.filter((id) => id !== scheduleId)
    }
  }

  onMounted(() => {
    void load()
    refreshTimer = setInterval(() => void load(true), REFRESH_INTERVAL_MS)
  })

  onScopeDispose(() => {
    if (refreshTimer != null) {
      clearInterval(refreshTimer)
    }
  })

  return {
    schedules: readonly(schedules),
    executions: readonly(executions),
    launchingIds: readonly(launchingIds),
    updatingIds: readonly(updatingIds),
    loading: readonly(loading),
    error: readonly(error),
    load,
    run,
    setEnabled,
  }
}
