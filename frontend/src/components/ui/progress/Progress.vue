<script setup lang="ts">
import type { ProgressRootProps } from "reka-ui";
import { ProgressIndicator, ProgressRoot, useForwardProps } from "reka-ui";
import type { HTMLAttributes } from "vue";
import { reactiveOmit } from "@vueuse/core";
import { cn } from "@/lib/utils";

const props = defineProps<ProgressRootProps & { class?: HTMLAttributes["class"] }>();

const delegatedProps = reactiveOmit(props, "class");
const forwarded = useForwardProps(delegatedProps);
</script>

<template>
  <ProgressRoot
    data-slot="progress"
    v-bind="forwarded"
    :class="cn('bg-primary/20 relative h-2 w-full overflow-hidden rounded-full', props.class)"
  >
    <ProgressIndicator
      data-slot="progress-indicator"
      class="bg-primary h-full w-full flex-1 rounded-full transition-all duration-300 ease-out"
      :style="{
        transform: `translateX(-${100 - (forwarded.modelValue != null ? Math.min(forwarded.modelValue / (forwarded.max ?? 100), 1) * 100 : 0)}%)`,
      }"
    />
  </ProgressRoot>
</template>
