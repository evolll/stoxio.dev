<script setup lang="ts">
import { computed, ref } from "vue";
import { CheckCircle2, ChevronRight, Loader2, Wrench } from "lucide-vue-next";

const props = defineProps<{
    name: string;
    phase: "start" | "end";
    args?: string;
    resultPreview?: string;
}>();

const expanded = ref(false);
// Computed, not a one-shot const: the chip is created at phase 'start' (no result yet) and updated
// to 'end' in place as the stream completes, so a plain const would never see the result arrive.
const hasResult = computed(() => props.phase === "end" && !!props.resultPreview);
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
      <ChevronRight
        v-if="hasResult"
        class="ml-auto size-3.5 shrink-0 transition-transform duration-200"
        :class="{ 'rotate-90': expanded }"
      />
    </button>
    <!-- grid-rows 0fr->1fr: animates open to the result's natural height, no clipping. -->
    <div class="result-collapse grid" :class="expanded && resultPreview ? 'grid-rows-[1fr]' : 'grid-rows-[0fr]'">
      <div class="min-h-0 overflow-hidden">
        <div
          class="border-t border-border/50 px-3 py-2 text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap break-all"
        >
          {{ resultPreview }}
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.result-collapse {
  transition: grid-template-rows 0.22s ease;
}
</style>
