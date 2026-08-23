<script setup lang="ts">
// Inline thinking text, rendered directly inside an expanded AgentProcessGroup. No own collapse or
// card chrome: the parent group already owns the fold, so the thought content shows plainly once
// the group is open (a nested fold-within-a-fold was redundant). A light "thinking" label keeps it
// visually distinct from tool-call chips.
import { Brain } from "lucide-vue-next";
import { useI18n } from "vue-i18n";

defineProps<{
    text: string;
}>();

const { t } = useI18n();
</script>

<template>
  <div class="my-1 px-1">
    <div class="mb-1 flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
      <Brain class="size-3.5 shrink-0" />
      <span>{{ t("chat.thinking") }}</span>
    </div>
    <div class="whitespace-pre-wrap text-xs leading-relaxed text-muted-foreground">
      {{ text }}
    </div>
  </div>
</template>
