<script setup lang="ts">
import type {ProgressRootProps} from "reka-ui"
import {ProgressIndicator, ProgressRoot, useForwardProps} from "reka-ui"
import type {HTMLAttributes} from "vue"
import {computed} from "vue"
import {reactiveOmit} from "@vueuse/core"

const props = withDefaults(
  defineProps<ProgressRootProps & {
    class?: HTMLAttributes["class"]
    /** Ring thickness in px */
    strokeWidth?: number
    /** Outer size in px */
    size?: number
  }>(),
  {
    strokeWidth: 2,
    size: 18,
    max: 100,
  },
)

const delegatedProps = reactiveOmit(props, "class", "strokeWidth", "size")
const forwarded = useForwardProps(delegatedProps)

const degrees = computed(() => {
  const v = (forwarded.modelValue ?? 0)
  const m = (forwarded.max ?? 100)
  return m > 0 ? (v / m) * 360 : 0
})

const inset = computed(() => `${props.strokeWidth}px`)
</script>

<template>
  <ProgressRoot
    data-slot="progress-circle"
    v-bind="forwarded"
    :class="['relative shrink-0 rounded-full', props.class]"
    :style="{ width: `${props.size}px`, height: `${props.size}px` }"
  >
    <!-- Track: full ring always visible (empty state shown via border) -->
    <div
      class="absolute inset-0 rounded-full border-border/40"
      :style="{ borderWidth: `${props.strokeWidth}px`, borderStyle: 'solid' }"
    />
    <!-- Progress fill: conic-gradient arc -->
    <ProgressIndicator
      data-slot="progress-circle-indicator"
      class="absolute inset-0 rounded-full transition-[background] duration-500 ease-out"
      :style="{
        background: `conic-gradient(currentColor 0deg, currentColor ${degrees}deg, transparent ${degrees}deg)`,
      }"
    />
    <!-- Center cutout to form the ring -->
    <div
      class="absolute rounded-full bg-background"
      :style="{ top: inset, left: inset, right: inset, bottom: inset }"
    />
  </ProgressRoot>
</template>
