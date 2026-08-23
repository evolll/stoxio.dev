<script setup lang="ts">
// Shared markdown renderer for every prose surface (chat answers, inline directive prose, news
// bodies). Centralizes the single MarkdownIt config and the .md-prose design-system styling so the
// three call sites no longer each carry their own instance and duplicated CSS. Line height and
// spacing come from .md-prose; the base text size and color are set here so call sites stay clean.
import { computed } from "vue";
import { renderMarkdown } from "@/lib/markdown";

const props = defineProps<{
    source: string | null | undefined;
}>();

const html = computed(() => renderMarkdown(props.source));
</script>

<template>
  <div class="md-prose text-base text-foreground" v-html="html" />
</template>
