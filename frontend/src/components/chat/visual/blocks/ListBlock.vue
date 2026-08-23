<script setup lang="ts">
import { Check } from "lucide-vue-next";
import type { VisualListNode } from "@/lib/visuals/types";

defineProps<{
    node: VisualListNode;
}>();

function markerClass(tone: VisualListNode["items"][number]["tone"]): string {
    if (tone === "primary") {
        return "text-primary";
    }
    if (tone === "info") {
        return "text-chart-2";
    }
    if (tone === "success") {
        return "text-chart-3";
    }
    if (tone === "warning") {
        return "text-chart-4";
    }
    if (tone === "danger") {
        return "text-destructive";
    }
    return "text-muted-foreground";
}
</script>

<template>
  <section>
    <h3 v-if="node.label" class="mb-2 text-[0.8rem] leading-snug font-semibold text-foreground">{{ node.label }}</h3>
    <ol class="m-0 list-none p-0">
      <li
        v-for="(item, index) in node.items"
        :key="`${item.label}:${index}`"
        class="grid items-start gap-2.5 rounded-md px-1.5 py-2.5 transition-colors hover:bg-muted/50 motion-reduce:transition-none"
        :class="node.marker === 'none' ? 'grid-cols-[minmax(0,1fr)_auto]' : 'grid-cols-[1.15rem_minmax(0,1fr)_auto]'"
      >
        <span
          v-if="node.marker !== 'none'"
          class="mt-0.5 flex size-[1.1rem] items-center justify-center font-mono text-[0.7rem]"
          :class="markerClass(item.tone)"
          aria-hidden="true"
        >
          <Check v-if="node.marker === 'check'" class="size-3.5" />
          <template v-else-if="node.marker === 'rank'">{{ index + 1 }}</template>
          <i v-else class="size-1 rounded-full bg-current" />
        </span>
        <span class="min-w-0">
          <strong class="block text-sm leading-relaxed font-medium text-foreground">{{ item.label }}</strong>
          <small v-if="item.detail" class="mt-0.5 block text-[0.78rem] leading-relaxed text-muted-foreground">{{
            item.detail
          }}</small>
        </span>
        <b v-if="item.value" class="font-mono text-[0.8rem] font-medium tabular-nums text-foreground">{{
          item.value
        }}</b>
      </li>
    </ol>
  </section>
</template>
