<script setup lang="ts">
import { ref } from 'vue'
import { Wrench, Loader2, CheckCircle2, ChevronDown, ChevronRight } from 'lucide-vue-next'

const props = defineProps<{
  name: string
  phase: 'start' | 'end'
  args?: string
  resultPreview?: string
}>()

const expanded = ref(false)
const hasResult = props.phase === 'end' && props.resultPreview
</script>

<template>
  <div class="my-1 rounded-lg border border-border/50 bg-muted/30">
    <button
      class="flex w-full items-center gap-2 px-3 py-1.5 text-xs text-muted-foreground"
      :class="hasResult ? 'cursor-pointer hover:text-foreground' : 'cursor-default'"
      @click="hasResult && (expanded = !expanded)"
    >
      <Loader2 v-if="phase === 'start'" class="size-3.5 shrink-0 animate-spin" />
      <CheckCircle2 v-else class="size-3.5 shrink-0 text-emerald-500" />
      <Wrench class="size-3 shrink-0" />
      <span class="font-medium">{{ name }}</span>
      <span v-if="phase === 'start' && args" class="truncate opacity-60">{{ args }}</span>
      <template v-if="hasResult">
        <ChevronDown v-if="expanded" class="ml-auto size-3.5 shrink-0" />
        <ChevronRight v-else class="ml-auto size-3.5 shrink-0" />
      </template>
    </button>
    <div v-if="expanded && resultPreview" class="border-t border-border/50 px-3 py-2 text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap break-all">
      {{ resultPreview }}
    </div>
  </div>
</template>
