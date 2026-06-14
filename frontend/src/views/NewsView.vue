<script setup lang="ts">
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import {newsApi} from '@/lib/services'
import type {NewsItem} from '@/lib/types'
import {Loader2} from 'lucide-vue-next'

const router = useRouter()
const { t } = useI18n()

const categories = ['GENERAL', 'MARKET', 'POLICY', 'INTERNATIONAL', 'DOMESTIC'] as const
const activeCategory = ref<string>('GENERAL')
const news = ref<NewsItem[]>([])
const loading = ref(false)

async function loadNews(category: string) {
  activeCategory.value = category
  loading.value = true
  try {
    news.value = await newsApi.byCategory(category.toLowerCase(), 30)
  } catch {
    news.value = []
  } finally {
    loading.value = false
  }
}

function formatTime(dateStr: string): string {
  const date = new Date(dateStr)
  const now = new Date()
  const diffMs = now.getTime() - date.getTime()
  const diffMin = Math.floor(diffMs / 60000)
  if (diffMin < 60) {
      return `${diffMin}m`
  }
  const diffHr = Math.floor(diffMin / 60)
  if (diffHr < 24) {
      return `${diffHr}h`
  }
  return date.toLocaleDateString()
}

onMounted(() => loadNews('GENERAL'))
</script>

<template>
  <div class="flex h-full flex-col">

    <main class="min-h-0 flex-1 overflow-y-auto">
      <div class="mx-auto max-w-3xl px-6 py-6">
        <h1 class="text-xl font-bold">{{ t('nav.news') }}</h1>
        <p class="mt-1 text-sm text-muted-foreground">{{ t('news.subtitle') }}</p>

        <!-- Category tabs -->
        <div class="mt-4 flex gap-1 border-b border-border pb-px">
          <button
            v-for="cat in categories"
            :key="cat"
            class="rounded-t-md px-3 py-1.5 text-sm font-medium transition-colors"
            :class="activeCategory === cat
              ? 'border-b-2 border-primary text-primary'
              : 'text-muted-foreground hover:text-foreground'"
            @click="loadNews(cat)"
          >
            {{ t(`news.category.${cat}`) }}
          </button>
        </div>

        <!-- Loading -->
        <div v-if="loading" class="flex items-center justify-center py-16">
          <Loader2 class="size-5 animate-spin text-muted-foreground" />
        </div>

        <!-- News list -->
        <div v-else-if="news.length" class="divide-y divide-border/50">
          <button
            v-for="item in news"
            :key="item.id"
            class="flex w-full flex-col gap-1 py-3 text-left transition-colors hover:bg-muted/30"
            @click="router.push({ name: 'news-detail', params: { id: item.id } })"
          >
            <div class="text-base font-medium leading-snug">{{ item.title }}</div>
            <div class="flex items-center gap-2 text-xs text-muted-foreground">
              <span>{{ item.source }}</span>
              <span>{{ formatTime(item.publishedAt) }}</span>
            </div>
          </button>
        </div>

        <!-- Empty -->
        <div v-else class="py-16 text-center text-sm text-muted-foreground">
          {{ t('news.empty') }}
        </div>
      </div>
    </main>
  </div>
</template>
