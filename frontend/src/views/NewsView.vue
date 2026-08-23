<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { newsApi } from "@/lib/services";
import type { NewsItem, Page } from "@/lib/types";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Loader2, Search } from "lucide-vue-next";

const router = useRouter();
const { t } = useI18n();

const categories = ["GENERAL", "MARKET", "POLICY", "INTERNATIONAL", "DOMESTIC"] as const;
const activeCategory = ref<string>("GENERAL");
const news = ref<NewsItem[]>([]);
const loading = ref(false);
const keyword = ref("");
const page = ref<Page<NewsItem> | null>(null);
const currentPage = ref(0);
const PAGE_SIZE = 12;

const visibleNews = computed(() => news.value);
const totalPages = computed(() => page.value?.totalPages ?? 0);
const hasPreviousPage = computed(() => currentPage.value > 0);
const hasNextPage = computed(() => currentPage.value + 1 < totalPages.value);

async function loadNews(category: string, nextPage = 0) {
    activeCategory.value = category;
    keyword.value = "";
    currentPage.value = nextPage;
    loading.value = true;
    try {
        const result = await newsApi.byCategory(category.toLowerCase(), nextPage, PAGE_SIZE);
        page.value = result;
        news.value = result.content;
    } catch {
        page.value = null;
        news.value = [];
    } finally {
        loading.value = false;
    }
}

async function searchNews(nextPage = 0) {
    const value = keyword.value.trim();
    if (!value) {
        await loadNews(activeCategory.value, nextPage);
        return;
    }
    currentPage.value = nextPage;
    loading.value = true;
    try {
        const result = await newsApi.search(value, nextPage, PAGE_SIZE);
        page.value = result;
        news.value = result.content;
    } catch {
        page.value = null;
        news.value = [];
    } finally {
        loading.value = false;
    }
}

function loadPage(nextPage: number) {
    if (keyword.value.trim()) {
        searchNews(nextPage);
        return;
    }
    loadNews(activeCategory.value, nextPage);
}

function formatTime(dateStr: string): string {
    const date = new Date(dateStr);
    const now = new Date();
    const diffMs = now.getTime() - date.getTime();
    const diffMin = Math.floor(diffMs / 60000);
    if (diffMin < 60) {
        return `${diffMin}m`;
    }
    const diffHr = Math.floor(diffMin / 60);
    if (diffHr < 24) {
        return `${diffHr}h`;
    }
    return date.toLocaleDateString();
}

function categoryText(category?: string): string {
    if (!category) {
        return t(`news.category.${activeCategory.value}`);
    }
    return t(`news.category.${category}`);
}

onMounted(() => loadNews("GENERAL"));
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div class="mx-auto max-w-5xl">
        <div
          class="mb-6 flex flex-col gap-4 border-b border-border/60 pb-4 md:flex-row md:items-end md:justify-between"
        >
          <div>
            <h1 class="font-display text-2xl font-bold tracking-tight text-foreground">{{ t("nav.news") }}</h1>
            <p class="mt-1 text-sm text-muted-foreground">{{ t("news.subtitle") }}</p>
          </div>
          <form class="flex w-full gap-2 md:w-80" @submit.prevent="searchNews(0)">
            <div class="relative min-w-0 flex-1">
              <Search
                class="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
              />
              <Input v-model="keyword" class="h-9 pl-9" :placeholder="t('news.searchPlaceholder')" />
            </div>
            <Button type="submit" size="sm" :disabled="loading">
              {{ t("common.search") }}
            </Button>
          </form>
        </div>

        <!-- Category tabs -->
        <div class="mb-4 flex flex-wrap gap-1">
          <button
            v-for="cat in categories"
            :key="cat"
            class="rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
            :class="
              activeCategory === cat
                ? 'bg-accent text-accent-foreground'
                : 'text-muted-foreground hover:bg-muted/60 hover:text-foreground'
            "
            @click="loadNews(cat, 0)"
          >
            {{ t(`news.category.${cat}`) }}
          </button>
        </div>

        <!-- Loading -->
        <div v-if="loading" class="flex items-center justify-center py-16">
          <Loader2 class="size-5 animate-spin text-muted-foreground" />
        </div>

        <!-- News list -->
        <div v-else-if="visibleNews.length" class="space-y-px">
          <button
            v-for="item in visibleNews"
            :key="item.id"
            class="row-hover flex w-full flex-col gap-2 rounded-lg px-3 py-3 text-left transition-colors"
            @click="router.push({ name: 'news-detail', params: { id: item.id } })"
          >
            <div class="flex items-start justify-between gap-3">
              <div class="min-w-0 text-base font-medium leading-snug text-foreground">{{ item.title }}</div>
              <Badge variant="secondary" class="text-[10px]">{{ categoryText(item.category) }}</Badge>
            </div>
            <p v-if="item.summary" class="line-clamp-2 text-sm leading-relaxed text-muted-foreground">
              {{ item.summary }}
            </p>
            <div class="flex items-center gap-2 text-xs text-muted-foreground">
              <span>{{ item.source }}</span>
              <span>·</span>
              <span>{{ formatTime(item.publishedAt) }}</span>
            </div>
          </button>
          <div class="mt-4 flex items-center justify-between gap-3 border-t border-border/60 pt-3">
            <Button
              variant="outline"
              size="sm"
              :disabled="loading || !hasPreviousPage"
              @click="loadPage(currentPage - 1)"
            >
              {{ t("common.previousPage") }}
            </Button>
            <span class="text-xs tabular-nums text-muted-foreground">
              {{ t("common.pageInfo", { page: currentPage + 1, total: Math.max(totalPages, 1) }) }}
            </span>
            <Button variant="outline" size="sm" :disabled="loading || !hasNextPage" @click="loadPage(currentPage + 1)">
              {{ t("common.nextPage") }}
            </Button>
          </div>
        </div>

        <!-- Empty -->
        <div v-else class="py-16 text-center text-sm text-muted-foreground">
          {{ t("news.empty") }}
        </div>
      </div>
    </main>
  </div>
</template>
