<script setup lang="ts">
// Route switch at the top of the agent sidebar. Each destination remains shareable and retains its
// own browser history entry.
import {useI18n} from 'vue-i18n'
import {RouterLink, useRoute} from 'vue-router'
import {MessageSquare, CalendarClock} from 'lucide-vue-next'

const {t} = useI18n()
const route = useRoute()
</script>

<template>
  <nav class="flex items-center gap-1 border-b border-border/50 px-1">
    <RouterLink
      :to="{ name: 'agent' }"
      class="hover-surface relative flex min-w-0 flex-1 items-center justify-center gap-1.5 rounded-md px-2 py-2 text-xs font-medium transition-colors"
      :class="route.name === 'agent'
        ? 'text-foreground'
        : 'text-muted-foreground hover:text-foreground'"
      :aria-current="route.name === 'agent' ? 'page' : undefined"
    >
      <MessageSquare class="size-3.5" />
      {{ t('schedule.tabChat') }}
      <span v-if="route.name === 'agent'" class="absolute inset-x-2 bottom-0 h-0.5 bg-primary" aria-hidden="true" />
    </RouterLink>
    <RouterLink
      :to="{ name: 'tasks' }"
      class="hover-surface relative flex min-w-0 flex-1 items-center justify-center gap-1.5 rounded-md px-2 py-2 text-xs font-medium transition-colors"
      :class="route.name === 'tasks'
        ? 'text-foreground'
        : 'text-muted-foreground hover:text-foreground'"
      :aria-current="route.name === 'tasks' ? 'page' : undefined"
    >
      <CalendarClock class="size-3.5" />
      {{ t('schedule.tabTasks') }}
      <span v-if="route.name === 'tasks'" class="absolute inset-x-2 bottom-0 h-0.5 bg-primary" aria-hidden="true" />
    </RouterLink>
  </nav>
</template>
