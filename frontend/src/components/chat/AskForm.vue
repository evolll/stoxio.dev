<script setup lang="ts">
// The askUser widget: a prominent question card the advisor shows when it pauses to ask the user a
// structured choice. Deliberately NOT rendered as a folded tool chip (see AgentChatView.groupResponse)
// because it is an action the user must take, not a background step. Single-choice submits on click;
// multi-choice toggles selections then confirms. Once answered (history view) it is read-only and
// highlights what was chosen.
import {ref, computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {Check} from 'lucide-vue-next'
import type {AskOption} from '@/lib/services/advisor.service'
import {Card, CardContent} from '@/components/ui/card'
import {Button} from '@/components/ui/button'

const props = defineProps<{
  askId: string
  question: string
  inputType: 'single' | 'multi'
  options: AskOption[]
  // Set once answered: the comma-joined labels the user chose. Renders the card read-only.
  answer?: string
  // False while the turn is busy (e.g. a sibling answer is already streaming), disabling submit.
  pending?: boolean
}>()

const emit = defineEmits<{ submit: [labels: string[]] }>()

const { t } = useI18n()

const answered = computed(() => props.answer != null && props.answer.length > 0)
// Labels chosen in this (already answered) card, parsed back from the stored answer for read-only
// highlighting. Comma-space matches how the backend joins selectedLabels.
const answeredLabels = computed(() =>
  answered.value ? props.answer!.split(', ').map((s) => s.trim()) : [],
)

const selected = ref<Set<string>>(new Set())

function isChosen(label: string): boolean {
  if (answered.value) {
    return answeredLabels.value.includes(label)
  }
  return selected.value.has(label)
}

function pick(label: string) {
  if (answered.value || props.pending) {
    return
  }
  if (props.inputType === 'single') {
    emit('submit', [label])
    return
  }
  // Multi: toggle, wait for explicit confirm.
  const next = new Set(selected.value)
  if (next.has(label)) {
    next.delete(label)
  } else {
    next.add(label)
  }
  selected.value = next
}

function confirm() {
  if (answered.value || props.pending || selected.value.size === 0) {
    return
  }
  emit('submit', Array.from(selected.value))
}
</script>

<template>
  <Card class="overflow-hidden border-primary/40">
    <CardContent class="space-y-3 py-3">
      <p class="text-sm font-medium">{{ question }}</p>
      <div class="flex flex-col gap-2">
        <button
          v-for="(option, i) in options"
          :key="i"
          type="button"
          class="flex w-full items-start gap-2 rounded-lg border px-3 py-2 text-left text-sm transition-colors"
          :class="[
            isChosen(option.label)
              ? 'border-primary bg-primary/10'
              : 'border-border hover:border-primary/50 hover:bg-muted/40',
            (answered || pending) ? 'cursor-default' : 'cursor-pointer',
          ]"
          :disabled="answered || pending"
          @click="pick(option.label)"
        >
          <Check
            v-if="isChosen(option.label)"
            class="mt-0.5 size-4 shrink-0 text-primary"
          />
          <span class="min-w-0">
            <span class="font-medium">{{ option.label }}</span>
            <span v-if="option.description" class="block text-xs text-muted-foreground">
              {{ option.description }}
            </span>
          </span>
        </button>
      </div>
      <div v-if="inputType === 'multi' && !answered" class="flex justify-end">
        <Button size="sm" :disabled="pending || selected.size === 0" @click="confirm">
          {{ t('chat.askConfirm') }}
        </Button>
      </div>
    </CardContent>
  </Card>
</template>
