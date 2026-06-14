<script setup lang="ts">
// News detail page — renders full content (Markdown) as sanitized HTML.
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { ExternalLink } from 'lucide-vue-next'
import { newsApi } from '@/lib/services'
import { renderMarkdown } from '@/lib/markdown'
import type { NewsItem } from '@/lib/types'

const props = defineProps<{ id: string }>()
const router = useRouter()
const { t } = useI18n()

const news = ref<NewsItem | null>(null)
const loading = ref(false)
const error = ref('')

// Backend `content` is Markdown — render it to HTML for display.
const renderedContent = computed(() => renderMarkdown(news.value?.content))

async function load() {
  loading.value = true
  error.value = ''
  try {
    news.value = await newsApi.byId(props.id)
  } catch (e) {
    error.value = e instanceof Error ? e.message : 'Failed to load news'
  } finally {
    loading.value = false
  }
}

// Navigate to related symbol
function openSymbol(symbol: string) {
  router.push({ name: 'instrument', params: { instrumentId: symbol } })
}

watch(() => props.id, load)
onMounted(load)
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">

    <!-- ═══ Content ═══ -->
    <main class="px-6 py-6 pb-24 lg:px-12">
      <div v-if="loading" class="space-y-4">
        <div class="skeleton h-8 w-3/4 rounded" />
        <div class="skeleton h-4 w-1/3 rounded" />
        <div class="skeleton h-64 rounded-xl" />
      </div>

      <p v-else-if="error" class="text-sm text-destructive">{{ error }}</p>

      <template v-else-if="news">
        <!-- Header -->
        <div class="mb-6">
          <h1 class="font-display text-2xl font-bold leading-tight tracking-tight text-foreground">
            {{ news.title }}
          </h1>
          <div class="mt-2 flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
            <span>{{ news.source }}</span>
            <span>·</span>
            <span>{{ news.publishedAt }}</span>
            <span v-if="news.symbol">·</span>
            <button
              v-if="news.symbol"
              class="font-medium text-primary hover:underline"
              @click="openSymbol(news.symbol)"
            >
              {{ news.symbol }}
            </button>
            <span v-if="news.category">·</span>
            <span v-if="news.category" class="rounded bg-muted px-1.5 py-0.5 text-xs">{{ news.category }}</span>
          </div>
        </div>

        <!-- Summary -->
        <div v-if="news.summary" class="mb-6 rounded-xl bg-muted/40 px-5 py-4 text-base leading-relaxed text-foreground">
          {{ news.summary }}
        </div>

        <!-- Content (rendered from Markdown) -->
        <div
          v-if="renderedContent"
          class="prose prose-sm max-w-none text-foreground"
          v-html="renderedContent"
        />

        <!-- External link -->
        <div v-if="news.url" class="mt-8 border-t border-border/50 pt-4">
          <a
            :href="news.url"
            target="_blank"
            rel="noopener"
            class="inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline"
          >
            {{ t('instrument.viewFullDetails') }}
            <ExternalLink class="size-3.5" />
          </a>
        </div>

      </template>
    </main>
  </div>
</template>

<style>
/* Prose styling for news content */
.prose {
  line-height: 1.75;
}
.prose p {
  margin-bottom: 1em;
}
.prose h2, .prose h3 {
  font-weight: 600;
  margin-top: 1.5em;
  margin-bottom: 0.5em;
}
.prose img {
  border-radius: 0.75rem;
  margin: 1.5em 0;
}
.prose a {
  color: var(--primary);
  text-decoration: underline;
  text-underline-offset: 2px;
}
.prose blockquote {
  border-left: 3px solid var(--border);
  padding-left: 1em;
  color: var(--muted-foreground);
  font-style: italic;
}
.prose ul, .prose ol {
  padding-left: 1.5em;
  margin-bottom: 1em;
}
.prose li {
  margin-bottom: 0.25em;
}
.prose table {
  width: 100%;
  border-collapse: collapse;
  margin: 1em 0;
}
.prose th, .prose td {
  border: 1px solid var(--border);
  padding: 0.5em 0.75em;
  text-align: left;
}
.prose th {
  background: var(--muted);
  font-weight: 600;
}
</style>
