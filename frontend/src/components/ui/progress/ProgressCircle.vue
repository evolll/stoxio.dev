<script setup lang="ts">
import type { HTMLAttributes } from "vue";
import { computed } from "vue";

const props = withDefaults(
    defineProps<{
        class?: HTMLAttributes["class"];
        modelValue?: number | null;
        max?: number;
        /** Ring thickness in px */
        strokeWidth?: number;
        /** Outer size in px */
        size?: number;
    }>(),
    {
        strokeWidth: 2,
        size: 18,
        max: 100,
    },
);

const normalizedValue = computed(() => {
    const max = props.max > 0 ? props.max : 100;
    const value = props.modelValue ?? 0;
    return Math.min(Math.max(value, 0), max);
});

const degrees = computed(() => {
    const max = props.max > 0 ? props.max : 100;
    return (normalizedValue.value / max) * 360;
});

const inset = computed(() => `${props.strokeWidth}px`);
</script>

<template>
  <div
    data-slot="progress-circle"
    role="progressbar"
    :aria-valuemin="0"
    :aria-valuemax="props.max"
    :aria-valuenow="normalizedValue"
    :class="['relative shrink-0 rounded-full', props.class]"
    :style="{ width: `${props.size}px`, height: `${props.size}px` }"
  >
    <div
      aria-hidden="true"
      class="absolute inset-0 rounded-full border-border/40"
      :style="{ borderWidth: `${props.strokeWidth}px`, borderStyle: 'solid' }"
    />
    <div
      aria-hidden="true"
      class="absolute inset-0 rounded-full transition-[background] duration-500 ease-out"
      :style="{
        background: `conic-gradient(currentColor 0deg, currentColor ${degrees}deg, transparent ${degrees}deg)`,
      }"
    />
    <div
      aria-hidden="true"
      class="absolute rounded-full bg-background"
      :style="{ top: inset, left: inset, right: inset, bottom: inset }"
    />
  </div>
</template>
