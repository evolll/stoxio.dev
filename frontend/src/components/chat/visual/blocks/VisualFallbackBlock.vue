<script setup lang="ts">
import { CircleAlert } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import type { VisualFallbackNode } from "@/lib/visuals/types";

defineProps<{
    node: VisualFallbackNode;
}>();

const { t } = useI18n();
</script>

<template>
  <aside class="mx-auto flex w-full min-w-0 items-start gap-3 rounded-lg bg-muted/55 px-3.5 py-3 text-muted-foreground">
    <CircleAlert class="mt-0.5 size-4 shrink-0" aria-hidden="true" />
    <div class="min-w-0">
      <strong v-if="node.title" class="block text-sm font-medium text-foreground">{{ node.title }}</strong>
      <p class="m-0 text-sm leading-relaxed">{{ t("chat.invalidDirective") }}</p>
    </div>
  </aside>
</template>
