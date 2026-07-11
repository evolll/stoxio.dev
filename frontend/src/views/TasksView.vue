<script setup lang="ts">
// Scheduled tasks page. Mirrors the agent-first shell: left column = mode switch + task list, center
// = the selected task's detail (decision A — an AGENT_RUN task links to its conversation thread; a
// STATIC_NOTIFY/price-alert task shows its config), plus a create form. The bell (built elsewhere)
// surfaces fires; this page manages the tasks themselves.
import {onMounted, ref, computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import {toast} from 'vue-sonner'
import {ApiError} from '@/lib/api'
import {scheduleApi} from '@/lib/services'
import type {ScheduledTaskVo, ScheduledTaskRequest} from '@/lib/types'
import SidebarModeSwitch from '@/components/chat/SidebarModeSwitch.vue'
import TaskList from '@/components/chat/TaskList.vue'
import TaskDetail from '@/components/chat/TaskDetail.vue'
import TaskCreateForm from '@/components/chat/TaskCreateForm.vue'

defineOptions({name: 'TasksView'})

const {t} = useI18n()
const router = useRouter()

const tasks = ref<ScheduledTaskVo[]>([])
const loading = ref(false)
const activeId = ref<string | undefined>(undefined)
const creating = ref(false)

const activeTask = computed(() => tasks.value.find((task) => task.id === activeId.value))

async function load() {
  loading.value = true
  try {
    tasks.value = await scheduleApi.list()
  } catch {
    toast.error(t('schedule.loadFailed'))
  } finally {
    loading.value = false
  }
}

function select(id: string) {
  creating.value = false
  activeId.value = id
}

function newTask() {
  activeId.value = undefined
  creating.value = true
}

async function toggle(id: string, enabled: boolean) {
  try {
    const updated = await scheduleApi.setEnabled(id, enabled)
    const idx = tasks.value.findIndex((task) => task.id === id)
    if (idx >= 0) {
      tasks.value[idx] = updated
    }
  } catch {
    toast.error(t('schedule.toggleFailed'))
  }
}

async function remove(id: string) {
  try {
    await scheduleApi.remove(id)
    tasks.value = tasks.value.filter((task) => task.id !== id)
    if (activeId.value === id) {
      activeId.value = undefined
    }
  } catch {
    toast.error(t('schedule.deleteFailed'))
  }
}

async function create(request: ScheduledTaskRequest) {
  try {
    const created = await scheduleApi.create(request)
    tasks.value = [created, ...tasks.value]
    creating.value = false
    activeId.value = created.id
    toast.success(t('schedule.createOk'))
  } catch (error) {
    toast.error(error instanceof ApiError ? error.message : t('schedule.createFailed'))
  }
}

// Opens an AGENT_RUN task's conversation thread in the chat view.
function openThread(conversationId: string) {
  router.push({name: 'agent', query: {conversation: conversationId}})
}

onMounted(load)
</script>

<template>
  <div class="flex h-full flex-col">
    <div class="flex min-h-0 flex-1">
      <!-- Left column: mode switch + task list. -->
      <div class="hidden flex-col md:flex">
        <div class="px-2 pt-3">
          <SidebarModeSwitch />
        </div>
        <TaskList
          class="flex-1"
          :tasks="tasks"
          :active-id="activeId"
          :loading="loading"
          @select="select"
          @toggle="toggle"
          @new-task="newTask"
        />
      </div>

      <!-- Center column: create form, or the selected task's detail, or an empty hint. -->
      <div class="flex min-w-0 flex-1 flex-col overflow-y-auto px-6 py-6 md:px-12 lg:px-16">
        <Transition name="content-fade" mode="out-in">
          <TaskCreateForm v-if="creating" key="create" @submit="create" @cancel="creating = false" />
          <TaskDetail
            v-else-if="activeTask"
            key="detail"
            :task="activeTask"
            @delete="remove"
            @open-thread="openThread"
          />
          <div v-else key="empty" class="flex flex-1 flex-col items-center justify-center gap-3 text-center">
            <p class="text-sm text-muted-foreground">{{ t('schedule.selectHint') }}</p>
            <button
              class="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-opacity hover:opacity-90"
              @click="newTask"
            >
              {{ t('schedule.newTask') }}
            </button>
          </div>
        </Transition>
      </div>
    </div>
  </div>
</template>
