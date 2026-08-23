import { onMounted, onScopeDispose, readonly, ref, shallowRef } from "vue";
import { adminApi } from "@/lib/services";
import type { AdminJobExecutionVo, AdminJobScheduleVo } from "@/lib/types";

const REFRESH_INTERVAL_MS = 5000;
const SCHEDULE_PAGE_SIZE = 25;
const EXECUTION_PAGE_SIZE = 25;

export function useAdminJobs() {
    const schedules = ref<AdminJobScheduleVo[]>([]);
    const executions = ref<AdminJobExecutionVo[]>([]);
    const launchingIds = ref<string[]>([]);
    const updatingIds = ref<string[]>([]);
    const retryingIds = ref<string[]>([]);
    const loading = shallowRef(true);
    const error = shallowRef("");
    const schedulePage = shallowRef(0);
    const scheduleTotal = shallowRef(0);
    const scheduleTotalPages = shallowRef(0);
    const executionPage = shallowRef(0);
    const executionTotal = shallowRef(0);
    const executionTotalPages = shallowRef(0);
    let refreshTimer: ReturnType<typeof setInterval> | null = null;
    let loadToken = 0;

    async function load(silent = false) {
        const token = ++loadToken;
        if (!silent) {
            loading.value = true;
        }
        try {
            const [scheduleResult, executionResult] = await Promise.all([
                adminApi.jobSchedules(schedulePage.value, SCHEDULE_PAGE_SIZE),
                adminApi.jobExecutions(executionPage.value, EXECUTION_PAGE_SIZE),
            ]);
            if (token !== loadToken) {
                return;
            }
            schedules.value = scheduleResult.content;
            scheduleTotal.value = scheduleResult.total;
            scheduleTotalPages.value =
                scheduleResult.totalPages ?? Math.ceil(scheduleResult.total / scheduleResult.size);
            executions.value = executionResult.content;
            executionTotal.value = executionResult.total;
            executionTotalPages.value =
                executionResult.totalPages ?? Math.ceil(executionResult.total / executionResult.size);
            error.value = "";
        } catch (cause) {
            if (!silent && token === loadToken) {
                error.value = cause instanceof Error ? cause.message : String(cause);
            }
        } finally {
            if (token === loadToken) {
                loading.value = false;
            }
        }
    }

    async function run(scheduleId: string) {
        launchingIds.value = [...launchingIds.value, scheduleId];
        try {
            await adminApi.runJobScheduleInBackground(scheduleId);
            await load(true);
        } finally {
            launchingIds.value = launchingIds.value.filter((id) => id !== scheduleId);
        }
    }

    async function setEnabled(scheduleId: string, enabled: boolean) {
        updatingIds.value = [...updatingIds.value, scheduleId];
        try {
            const updated = await adminApi.setJobScheduleEnabled(scheduleId, enabled);
            schedules.value = schedules.value.map((schedule) => (schedule.id === scheduleId ? updated : schedule));
        } finally {
            updatingIds.value = updatingIds.value.filter((id) => id !== scheduleId);
        }
    }

    async function retry(executionId: string) {
        retryingIds.value = [...retryingIds.value, executionId];
        try {
            await adminApi.retryJobExecution(executionId);
            await load(true);
        } finally {
            retryingIds.value = retryingIds.value.filter((id) => id !== executionId);
        }
    }

    function previousSchedulePage() {
        if (schedulePage.value <= 0) {
            return;
        }
        schedulePage.value -= 1;
        void load();
    }

    function nextSchedulePage() {
        if (schedulePage.value >= scheduleTotalPages.value - 1) {
            return;
        }
        schedulePage.value += 1;
        void load();
    }

    function previousExecutionPage() {
        if (executionPage.value <= 0) {
            return;
        }
        executionPage.value -= 1;
        void load();
    }

    function nextExecutionPage() {
        if (executionPage.value >= executionTotalPages.value - 1) {
            return;
        }
        executionPage.value += 1;
        void load();
    }

    onMounted(() => {
        void load();
        refreshTimer = setInterval(() => void load(true), REFRESH_INTERVAL_MS);
    });

    onScopeDispose(() => {
        if (refreshTimer != null) {
            clearInterval(refreshTimer);
        }
    });

    return {
        schedules: readonly(schedules),
        executions: readonly(executions),
        launchingIds: readonly(launchingIds),
        updatingIds: readonly(updatingIds),
        retryingIds: readonly(retryingIds),
        loading: readonly(loading),
        error: readonly(error),
        schedulePage: readonly(schedulePage),
        scheduleTotal: readonly(scheduleTotal),
        scheduleTotalPages: readonly(scheduleTotalPages),
        executionPage: readonly(executionPage),
        executionTotal: readonly(executionTotal),
        executionTotalPages: readonly(executionTotalPages),
        load,
        run,
        setEnabled,
        retry,
        previousSchedulePage,
        nextSchedulePage,
        previousExecutionPage,
        nextExecutionPage,
    };
}
