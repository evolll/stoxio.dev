<script setup lang="ts">
// Collapsible group that merges a run of adjacent thinking / tool-call steps into a single block,
// the way ChatGPT folds its "thought process". While the turn is still streaming the group is
// expanded so the live steps are visible; once generation finishes it collapses to a one-line
// summary the user can re-open. Each step inside still renders with the existing ThinkingBlock /
// ToolCallChip components.
import { ref, computed, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Brain, ChevronRight, Loader2 } from "lucide-vue-next";
import ThinkingBlock from "@/components/chat/ThinkingBlock.vue";
import ToolCallChip from "@/components/chat/ToolCallChip.vue";

// Step shapes accepted by the group. Kept local (a <script setup> block cannot export types); the
// parent passes structurally-compatible objects, so no shared import is needed.
interface ThinkingStep {
    type: "thinking";
    text: string;
}

interface ToolStep {
    type: "tool";
    name: string;
    phase: "start" | "end";
    args?: string;
    resultPreview?: string;
}

type ProcessStep = ThinkingStep | ToolStep;

const props = defineProps<{
    steps: ProcessStep[];
    /** True while this group's turn is still streaming; drives the spinner and auto-expand. */
    running: boolean;
}>();

const { t } = useI18n();

// Expanded while running so live progress shows; user can still toggle. Collapses once the turn ends.
const expanded = ref(props.running);
watch(
    () => props.running,
    (running) => {
        expanded.value = running;
    },
);

const toolCount = computed(() => props.steps.filter((s) => s.type === "tool").length);

const summary = computed(() => {
    if (props.running) return t("chat.usingTools");
    const n = toolCount.value;
    return n > 0 ? t("chat.processSummary", { n }) : t("chat.processSummaryNone");
});
</script>

<template>
  <div class="my-1 rounded-lg border border-border/50 bg-muted/30">
    <button
      class="flex w-full items-center gap-2 px-3 py-2 text-xs text-muted-foreground transition-colors hover:text-foreground"
      @click="expanded = !expanded"
    >
      <Loader2 v-if="running" class="size-3.5 shrink-0 animate-spin" />
      <Brain v-else class="size-3.5 shrink-0" />
      <span class="font-medium">{{ summary }}</span>
      <ChevronRight
        class="ml-auto size-3.5 shrink-0 transition-transform duration-200"
        :class="{ 'rotate-90': expanded }"
      />
    </button>
    <!-- grid-rows 0fr->1fr animates to the steps' natural height without hard-coding a max-height,
         so long thinking/tool runs are never clipped (unlike a fixed max-height transition). -->
    <div class="process-collapse grid" :class="expanded ? 'grid-rows-[1fr]' : 'grid-rows-[0fr]'">
      <div class="min-h-0 overflow-hidden">
        <div class="border-t border-border/50 px-2 py-1.5">
          <template v-for="(step, i) in steps" :key="i">
            <ThinkingBlock v-if="step.type === 'thinking'" :text="step.text" />
            <ToolCallChip
              v-else
              :name="step.name"
              :phase="step.phase"
              :args="step.args"
              :result-preview="step.resultPreview"
            />
          </template>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.process-collapse {
  transition: grid-template-rows 0.22s ease;
}
</style>
