import {apiDelete, apiGet, apiPost, apiPut} from '../api'
import type {ScheduledTaskRequest, ScheduledTaskVo} from '../types'

/**
 * The user's scheduled tasks. RESTful resource under /scheduled-tasks: list, create, fetch one,
 * toggle enabled (a sub-resource), and cancel.
 */
export const scheduleApi = {
  list: () => apiGet<ScheduledTaskVo[]>('/scheduled-tasks'),

  get: (id: string) => apiGet<ScheduledTaskVo>(`/scheduled-tasks/${id}`),

  create: (body: ScheduledTaskRequest) =>
    apiPost<ScheduledTaskVo>('/scheduled-tasks', body),

  setEnabled: (id: string, enabled: boolean) =>
    apiPut<ScheduledTaskVo>(`/scheduled-tasks/${id}/enabled`, {enabled}),

  remove: (id: string) => apiDelete<void>(`/scheduled-tasks/${id}`),
}
