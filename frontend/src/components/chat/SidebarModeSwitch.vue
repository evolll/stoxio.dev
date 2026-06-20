<script setup lang="ts">
// Segmented control at the top of the agent left sidebar, toggling between the chat history (/) and
// the scheduled tasks list (/tasks). Drives real routes (not in-component tabs) so each view is
// shareable, refreshable, and has its own back-forward entry.
import {useI18n} from 'vue-i18n'
import {RouterLink, useRoute} from 'vue-router'
import {MessageSquare, CalendarClock} from 'lucide-vue-next'

const {t} = useI18n()
const route = useRoute()
</script>

<template>
  <div class="flex items-center gap-1 rounded-lg border border-border/60 p-1">
    <RouterLink
      :to="{ name: 'agent' }"
      class="flex flex-1 items-center justify-center gap-1.5 rounded-md px-2 py-1.5 text-xs font-medium transition-colors"
      :class="route.name === 'agent'
        ? 'bg-primary text-primary-foreground'
        : 'text-muted-foreground hover:bg-accent'"
    >
      <MessageSquare class="size-3.5" />
      {{ t('schedule.tabChat') }}
    </RouterLink>
    <RouterLink
      :to="{ name: 'tasks' }"
      class="flex flex-1 items-center justify-center gap-1.5 rounded-md px-2 py-1.5 text-xs font-medium transition-colors"
      :class="route.name === 'tasks'
        ? 'bg-primary text-primary-foreground'
        : 'text-muted-foreground hover:bg-accent'"
    >
      <CalendarClock class="size-3.5" />
      {{ t('schedule.tabTasks') }}
    </RouterLink>
  </div>
</template>
