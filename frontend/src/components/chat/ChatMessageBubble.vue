<script setup lang="ts">
import {computed} from 'vue'
import MarkdownIt from 'markdown-it'

const props = defineProps<{
  role: 'user' | 'assistant'
  text: string
}>()

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
})

const rendered = computed(() => {
  if (props.role === 'user') {
      return ''
  }
  return md.render(props.text)
})
</script>

<template>
  <!-- User: right-aligned bubble -->
  <div v-if="role === 'user'" class="flex justify-end">
    <div class="max-w-[75%] rounded-2xl bg-primary px-4 py-2.5 text-base leading-relaxed whitespace-pre-wrap text-primary-foreground">
      {{ text }}
    </div>
  </div>

  <!-- Assistant: full-width, no bubble, subtle styling -->
  <div v-else class="chat-md text-base leading-relaxed text-foreground" v-html="rendered" />
</template>

<style>
.chat-md h1,
.chat-md h2,
.chat-md h3 {
  font-weight: 600;
  margin-top: 1em;
  margin-bottom: 0.375em;
}
.chat-md h1 { font-size: 1.25em; }
.chat-md h2 { font-size: 1.125em; }
.chat-md h3 { font-size: 1em; }

.chat-md p {
  margin-bottom: 0.625em;
}
.chat-md p:last-child {
  margin-bottom: 0;
}

.chat-md ul,
.chat-md ol {
  padding-left: 1.5em;
  margin-bottom: 0.625em;
}
.chat-md li {
  margin-bottom: 0.25em;
}
.chat-md ul {
  list-style-type: disc;
}
.chat-md ol {
  list-style-type: decimal;
}

.chat-md code {
  font-family: var(--font-mono, 'JetBrains Mono', ui-monospace, monospace);
  background-color: hsl(var(--muted));
  border-radius: var(--radius-sm, 4px);
  padding: 0.15em 0.4em;
  font-size: 0.875em;
}

.chat-md pre {
  background-color: hsl(var(--muted));
  border: 1px solid hsl(var(--border));
  border-radius: var(--radius, 6px);
  padding: 0.875em 1em;
  margin-bottom: 0.625em;
  overflow-x: auto;
}
.chat-md pre code {
  background: none;
  padding: 0;
  font-size: 0.8125em;
  border: none;
}

.chat-md blockquote {
  border-left: 3px solid hsl(var(--border));
  padding-left: 0.875em;
  margin-left: 0;
  margin-bottom: 0.625em;
  color: hsl(var(--muted-foreground));
}

.chat-md table {
  border-collapse: collapse;
  margin-bottom: 0.625em;
  font-size: 0.875em;
  width: 100%;
}
.chat-md th,
.chat-md td {
  border: 1px solid hsl(var(--border));
  padding: 0.5em 0.75em;
  text-align: left;
}
.chat-md th {
  background-color: hsl(var(--muted));
  font-weight: 600;
}

.chat-md a {
  color: hsl(var(--primary));
  text-decoration: underline;
  text-underline-offset: 2px;
}
.chat-md a:hover {
  opacity: 0.8;
}

.chat-md hr {
  border: none;
  border-top: 1px solid hsl(var(--border));
  margin: 1em 0;
}

.chat-md strong {
  font-weight: 600;
}
.chat-md em {
  font-style: italic;
}
</style>
