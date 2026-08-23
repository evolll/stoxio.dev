<script setup lang="ts">
import { ref } from "vue";
import { useI18n } from "vue-i18n";
import { Bot } from "lucide-vue-next";

const { t } = useI18n();

const emit = defineEmits<{ select: [prompt: string] }>();

const quickPrompts = [
    { key: "aapl", prompt: "How is AAPL doing?" },
    { key: "portfolio", prompt: "Show my portfolio P/L" },
    { key: "movers", prompt: "What are today's movers?" },
    { key: "sector", prompt: "Which sectors are strongest today?" },
    { key: "macro", prompt: "How are the latest macro indicators?" },
    { key: "news", prompt: "Summarize today’s market news" },
    { key: "plan", prompt: "Help me build an investment plan" },
];

function pickRandom<T>(items: T[], count: number): T[] {
    const copy = [...items];
    for (let i = copy.length - 1; i > 0; i -= 1) {
        const j = Math.floor(Math.random() * (i + 1));
        const current = copy[i];
        copy[i] = copy[j];
        copy[j] = current;
    }
    return copy.slice(0, count);
}

const visiblePrompts = ref(pickRandom(quickPrompts, 3));
</script>

<template>
  <div class="flex h-full flex-col items-center justify-center text-center">
    <div class="mb-4 flex size-16 items-center justify-center rounded-2xl bg-primary/10">
      <Bot class="size-8 text-primary" />
    </div>
    <h2 class="font-display text-xl font-semibold text-foreground">{{ t("chat.askAdvisor") }}</h2>
    <p class="mt-1.5 text-sm text-muted-foreground">{{ t("chat.tryExample") }}</p>
    <div class="mt-6 flex flex-wrap justify-center gap-2">
      <button
        v-for="(item, i) in visiblePrompts"
        :key="i"
        class="rounded-full border border-border bg-card px-4 py-2 text-sm font-medium text-muted-foreground transition-colors hover:border-primary/40 hover:text-foreground"
        @click="emit('select', item.prompt)"
      >
        {{ t(`chat.quickPrompts.${item.key}`) }}
      </button>
    </div>
    <!-- Slot for extra content below quick prompts (e.g. continue-conversation card) -->
    <slot />
  </div>
</template>
