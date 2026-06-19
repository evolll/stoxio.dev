<script setup lang="ts">
// A slim context-usage gauge: how much of the model's context window the latest turn occupies.
// Hidden until there is a token figure to show. Color warms as the conversation fills the window.
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip'

const props = defineProps<{
  tokens: number | null
  contextWindow: number
  model?: string
}>()

const { t } = useI18n()

const ratio = computed(() => {
  if (props.tokens == null || props.contextWindow <= 0) {
    return 0
  }
  return Math.min(props.tokens / props.contextWindow, 1)
})

const percent = computed(() => Math.round(ratio.value * 100))

// Track fill color warms with usage: muted under 70%, amber 70-90%, destructive above 90%.
const fillClass = computed(() => {
  if (ratio.value >= 0.9) {
    return 'bg-destructive'
  }
  if (ratio.value >= 0.7) {
    return 'bg-amber-500'
  }
  return 'bg-muted-foreground/50'
})

// Compact token count, e.g. 1234 -> "1.2k", 128000 -> "128k".
function compact(n: number): string {
  if (n < 1000) {
    return String(n)
  }
  const k = n / 1000
  return `${k >= 100 ? Math.round(k) : k.toFixed(1).replace(/\.0$/, '')}k`
}

const label = computed(() =>
  props.tokens == null
    ? ''
    : `${compact(props.tokens)} / ${compact(props.contextWindow)} · ${percent.value}%`,
)
</script>

<template>
  <Tooltip v-if="tokens != null">
    <TooltipTrigger as-child>
      <div class="flex items-center gap-1.5 text-[10px] text-muted-foreground">
        <div class="h-1 w-16 overflow-hidden rounded-full bg-border/60">
          <div class="h-full rounded-full transition-all" :class="fillClass" :style="{ width: `${percent}%` }" />
        </div>
        <span class="tabular-nums">{{ label }}</span>
      </div>
    </TooltipTrigger>
    <TooltipContent>
      {{ t('chat.contextUsage', { used: tokens, total: contextWindow }) }}<template v-if="model"> · {{ model }}</template>
    </TooltipContent>
  </Tooltip>
</template>
