<script setup lang="ts">
// A compact circular context-usage gauge using ProgressCircle.
// Color warms as the conversation fills the context window.
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { ProgressCircle } from "@/components/ui/progress";

const props = defineProps<{
    tokens: number | null;
    contextWindow: number;
    model?: string;
}>();

const { t } = useI18n();

const ratio = computed(() => {
    if (props.tokens == null || props.contextWindow <= 0) {
        return 0;
    }
    return Math.min(props.tokens / props.contextWindow, 1);
});

const value = computed(() => Math.round(ratio.value * 100));

// Track color warms with usage: muted under 70%, amber 70-90%, destructive above 90%.
const indicatorColor = computed(() => {
    if (ratio.value >= 0.9) {
        return "text-destructive";
    }
    if (ratio.value >= 0.7) {
        return "text-amber-500";
    }
    return "text-muted-foreground";
});

function compact(n: number): string {
    if (n < 1000) {
        return String(n);
    }
    const k = n / 1000;
    return `${k >= 100 ? Math.round(k) : k.toFixed(1).replace(/\.0$/, "")}k`;
}

const tooltipLabel = computed(() => {
    if (props.contextWindow <= 0) {
        return t("chat.noContextUsage", { total: "--" });
    }
    if (props.tokens == null) {
        return t("chat.noContextUsage", { total: compact(props.contextWindow) });
    }
    return t("chat.contextUsage", { used: props.tokens, total: props.contextWindow });
});
</script>

<template>
  <Tooltip>
    <TooltipTrigger as-child>
      <ProgressCircle
        :model-value="value"
        :max="100"
        :size="18"
        :stroke-width="2"
        :class="indicatorColor"
        :aria-label="tooltipLabel"
      />
    </TooltipTrigger>
    <TooltipContent>
      {{ tooltipLabel }}
    </TooltipContent>
  </Tooltip>
</template>
