<script setup lang="ts">
import type { VisualEvidenceItem, VisualEvidenceNode } from "@/lib/visuals/types";

defineProps<{
    node: VisualEvidenceNode;
}>();

function strengthDotClass(strength: VisualEvidenceItem["strength"]): string {
    if (strength === "strong") {
        return "bg-chart-3";
    }
    if (strength === "moderate") {
        return "bg-chart-2";
    }
    if (strength === "open") {
        return "border border-chart-4 bg-transparent";
    }
    return "bg-muted-foreground";
}
</script>

<template>
  <section>
    <h3 v-if="node.label" class="mb-2 text-[0.8rem] font-semibold text-foreground">{{ node.label }}</h3>
    <div>
      <article
        v-for="(item, index) in node.items"
        :key="`${item.basis}:${index}`"
        class="grid grid-cols-[minmax(6rem,0.32fr)_minmax(0,1fr)] gap-4 rounded-md px-1.5 py-3 transition-colors hover:bg-muted/40 [&+article]:border-t [&+article]:border-border/70 max-[520px]:grid-cols-1 max-[520px]:gap-1.5 motion-reduce:transition-none"
      >
        <header class="flex items-baseline gap-2 text-xs leading-[1.45] text-muted-foreground">
          <i class="size-[0.42rem] shrink-0 rounded-full" :class="strengthDotClass(item.strength)" aria-hidden="true" />
          <span>{{ item.basis }}</span>
        </header>
        <div>
          <strong class="block text-sm leading-[1.55] font-medium text-foreground">{{ item.fact }}</strong>
          <p v-if="item.interpretation" class="mt-1 text-[0.8rem] leading-relaxed text-muted-foreground">
            {{ item.interpretation }}
          </p>
        </div>
      </article>
    </div>
  </section>
</template>
