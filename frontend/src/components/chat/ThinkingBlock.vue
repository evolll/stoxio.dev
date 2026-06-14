<script setup lang="ts">
import { ref } from 'vue'
import { ChevronDown, ChevronRight, Brain } from 'lucide-vue-next'

defineProps<{
  text: string
}>()

const expanded = ref(false)
</script>

<template>
  <div class="my-1 rounded-lg border border-border/50 bg-muted/30">
    <button
      class="flex w-full items-center gap-2 px-3 py-2 text-xs text-muted-foreground transition-colors hover:text-foreground"
      @click="expanded = !expanded"
    >
      <Brain class="size-3.5 shrink-0" />
      <span class="font-medium">Thinking</span>
      <ChevronDown v-if="expanded" class="ml-auto size-3.5" />
      <ChevronRight v-else class="ml-auto size-3.5" />
    </button>
    <div v-if="expanded" class="border-t border-border/50 px-3 py-2 text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap">
      {{ text }}
    </div>
  </div>
</template>
