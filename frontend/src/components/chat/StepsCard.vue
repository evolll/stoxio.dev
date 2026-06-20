<script setup lang="ts">
// Generic process / step list. By-value: the model transcribes steps inline, domain-agnostic.
// Each step's status drives its marker: done (check), active (filled), pending (hollow). When items
// omit status, `current` selects the active one (earlier = done, later = pending) so the model can
// describe progress with a single index instead of tagging every step.
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {Check} from 'lucide-vue-next'
import type {StepItem} from '@/lib/types'
import {Card, CardContent} from '@/components/ui/card'

const props = defineProps<{
  items: StepItem[]
  current?: number
}>()

const { t } = useI18n()

type Status = 'done' | 'active' | 'pending'

// Resolve each step's effective status: explicit status wins; otherwise derive from `current`.
const resolved = computed<{ step: StepItem; status: Status }[]>(() =>
  props.items.map((step, i) => {
    let status: Status = step.status ?? 'pending'
    if (!step.status && props.current != null) {
      status = i < props.current ? 'done' : i === props.current ? 'active' : 'pending'
    }
    return { step, status }
  }),
)
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="py-3">
      <ol v-if="resolved.length" class="relative space-y-4">
        <li
          v-for="(entry, i) in resolved"
          :key="i"
          class="relative pl-7"
        >
          <span
            v-if="i < resolved.length - 1"
            class="absolute left-[10px] top-6 h-[calc(100%-0.5rem)] w-px"
            :class="entry.status === 'done' ? 'bg-primary' : 'bg-border'"
            aria-hidden="true"
          />
          <!-- Marker: numbered/hollow for pending, filled for active, check for done. -->
          <span
            class="absolute left-0 top-0 flex size-[21px] items-center justify-center rounded-full border text-[11px] font-semibold"
            :class="{
              'border-primary bg-primary text-primary-foreground': entry.status === 'done',
              'border-primary bg-primary/15 text-primary': entry.status === 'active',
              'border-border bg-background text-muted-foreground': entry.status === 'pending',
            }"
          >
            <Check v-if="entry.status === 'done'" class="size-3" />
            <template v-else>{{ i + 1 }}</template>
          </span>
          <div
            class="text-sm font-medium"
            :class="entry.status === 'pending' ? 'text-muted-foreground' : 'text-foreground'"
          >
            {{ entry.step.title }}
          </div>
          <p v-if="entry.step.detail" class="mt-0.5 text-sm leading-relaxed text-muted-foreground">
            {{ entry.step.detail }}
          </p>
        </li>
      </ol>
      <div v-else class="text-sm text-muted-foreground">
        {{ t('chat.noSteps') }}
      </div>
    </CardContent>
  </Card>
</template>
