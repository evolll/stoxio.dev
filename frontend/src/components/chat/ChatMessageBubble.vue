<script setup lang="ts">
import MarkdownText from "@/components/MarkdownText.vue";

defineProps<{
    role: "user" | "assistant";
    text: string;
}>();
</script>

<template>
  <!-- User: right-aligned bubble -->
  <div v-if="role === 'user'" class="flex justify-end">
    <div
      class="max-w-[75%] rounded-2xl bg-primary px-4 py-2.5 text-base leading-relaxed whitespace-pre-wrap text-primary-foreground"
    >
      {{ text }}
    </div>
  </div>

  <!-- Assistant: full-width, no bubble, markdown rendered with shared prose style -->
  <MarkdownText v-else :source="text" />
</template>
