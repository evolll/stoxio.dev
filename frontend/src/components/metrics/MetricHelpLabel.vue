<script setup lang="ts">
import { Info } from "lucide-vue-next";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

defineProps<{
    label: string;
    description: string;
}>();
</script>

<template>
  <span class="inline-flex items-center gap-1.5">
    <span>{{ label }}</span>
    <Tooltip>
      <TooltipTrigger as-child>
        <button
          type="button"
          class="inline-flex shrink-0 text-muted-foreground/70 transition-colors hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring/50"
          :aria-label="description"
        >
          <Info class="size-3.5" />
        </button>
      </TooltipTrigger>
      <TooltipContent class="max-w-72 text-sm leading-relaxed">
        {{ description }}
      </TooltipContent>
    </Tooltip>
  </span>
</template>
