import { apiDelete, apiGet, apiPost, apiPut } from "../api";
import type { ScheduledTaskRequest, ScheduledTaskRunVo, ScheduledTaskVo } from "../types";

/**
 * The user's scheduled tasks. RESTful resource under /user/tasks: list, create, fetch one,
 * toggle enabled (a sub-resource), and cancel.
 */
export const scheduleApi = {
    list: () => apiGet<ScheduledTaskVo[]>("/user/tasks"),

    get: (taskId: string) => apiGet<ScheduledTaskVo>(`/user/tasks/${taskId}`),

    runs: (taskId: string) => apiGet<ScheduledTaskRunVo[]>(`/user/tasks/${taskId}/runs`),

    create: (body: ScheduledTaskRequest) => apiPost<ScheduledTaskVo>("/user/tasks", body),

    setEnabled: (taskId: string, enabled: boolean) =>
        apiPut<ScheduledTaskVo>(`/user/tasks/${taskId}/enabled`, { enabled }),

    remove: (taskId: string) => apiDelete<void>(`/user/tasks/${taskId}`),
};
