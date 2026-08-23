<script setup lang="ts">
import type { HTMLAttributes } from "vue";
import { cn } from "@/lib/utils";

const props = defineProps<{
    class?: HTMLAttributes["class"];
}>();
</script>

<template>
  <tr
    data-slot="table-row"
    :class="cn('row-hover border-b border-border/50 transition-colors data-[state=selected]:bg-accent', props.class)"
  >
    <slot />
  </tr>
</template>
