<script setup lang="ts">
// Generic vertical timeline. By-value: the model transcribes events (time/title/detail/tag) straight
// into the directive JSON, so this widget is domain-agnostic — it knows nothing about instruments.
// An item with a `link` is clickable; the host decides how to open it (emit passes the raw link up).
import {useI18n} from 'vue-i18n'
import type {TimelineItem} from '@/lib/types'
import {Card, CardContent} from '@/components/ui/card'
import {Badge} from '@/components/ui/badge'

defineProps<{
  items: TimelineItem[]
}>()

const emit = defineEmits<{ openLink: [link: string] }>()

const { t } = useI18n()
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="py-3">
      <ol v-if="items.length" class="relative space-y-4">
        <li
          v-for="(item, i) in items"
          :key="i"
          class="relative pl-6"
        >
          <!-- Connector line (skipped on the last item) + node dot. -->
          <span
            v-if="i < items.length - 1"
            class="absolute left-[5px] top-2 h-full w-px bg-border"
            aria-hidden="true"
          />
          <span
            class="absolute left-0 top-1 size-[11px] rounded-full border-2 border-primary bg-background"
            aria-hidden="true"
          />
          <div class="flex flex-wrap items-baseline gap-x-2 gap-y-0.5">
            <span class="text-xs tabular-nums text-muted-foreground">{{ item.time }}</span>
            <Badge v-if="item.tag" variant="secondary" class="text-[10px]">{{ item.tag }}</Badge>
          </div>
          <component
            :is="item.link ? 'button' : 'div'"
            class="mt-0.5 block text-left text-sm font-medium"
            :class="item.link ? 'hover:underline' : ''"
            @click="item.link && emit('openLink', item.link)"
          >
            {{ item.title }}
          </component>
          <p v-if="item.detail" class="mt-0.5 text-sm leading-relaxed text-muted-foreground">
            {{ item.detail }}
          </p>
        </li>
      </ol>
      <div v-else class="text-sm text-muted-foreground">
        {{ t('chat.noTimeline') }}
      </div>
    </CardContent>
  </Card>
</template>
