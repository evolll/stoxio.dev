<script setup lang="ts">
import type { VisualHeader } from "@/lib/visuals/types";

defineProps<{
    header?: VisualHeader;
    footer?: string;
}>();
</script>

<template>
  <figure data-research-figure class="my-6 min-w-0">
    <figcaption v-if="header" class="mb-3.5">
      <h2 class="m-0 text-[1.05rem] leading-[1.45] font-semibold tracking-normal text-foreground">
        {{ header.title }}
      </h2>
      <p v-if="header.subtitle" class="mt-1 text-sm leading-relaxed text-muted-foreground">{{ header.subtitle }}</p>
    </figcaption>
    <div class="min-w-0">
      <slot />
    </div>
    <footer v-if="footer" class="mt-3.5 text-xs leading-relaxed text-muted-foreground">
      <span class="mb-2 block w-10 border-t border-border/70" aria-hidden="true" />
      {{ footer }}
    </footer>
  </figure>
</template>
