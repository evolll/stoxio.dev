<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { adminApi } from "@/lib/services";
import type { AdminConversationVo } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ArrowLeft, ChevronLeft, ChevronRight, Loader2, MessageSquare, Search, UserRound } from "lucide-vue-next";

const { t, locale } = useI18n();
const router = useRouter();
const route = useRoute();
const PAGE_SIZE = 25;

const items = ref<AdminConversationVo[]>([]);
const loading = ref(false);
const error = ref("");
const page = ref(0);
const total = ref(0);
const totalPages = ref(0);
const keyword = ref("");
const userIdFilter = computed(() => {
    const raw = route.params.userId;
    const parsed = typeof raw === "string" ? Number(raw) : Number.NaN;
    return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : null;
});

async function load() {
    loading.value = true;
    error.value = "";
    try {
        const result = await adminApi.conversations(
            page.value,
            PAGE_SIZE,
            userIdFilter.value ?? undefined,
            keyword.value.trim() || undefined,
        );
        items.value = result?.content ?? [];
        total.value = result?.total ?? 0;
        totalPages.value = result?.totalPages ?? Math.ceil((result?.total ?? 0) / PAGE_SIZE);
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

function search() {
    page.value = 0;
    load();
}

function clearSearch() {
    keyword.value = "";
    search();
}

function prevPage() {
    if (page.value > 0) {
        page.value--;
        load();
    }
}

function nextPage() {
    if (page.value < totalPages.value - 1) {
        page.value++;
        load();
    }
}

function viewMessages(conversationId: string) {
    router.push({ name: "admin-conversation-messages", params: { id: conversationId } });
}

function openUser(userId: number) {
    router.push({ name: "admin-user-detail", params: { userId } });
}

function backToUserDetail() {
    if (userIdFilter.value != null) {
        router.push({ name: "admin-user-detail", params: { userId: userIdFilter.value } });
    }
}

async function clearUserFilter() {
    page.value = 0;
    await router.replace({ name: "admin-conversations" });
    load();
}

function formatTime(value: string): string {
    const date = new Date(value);
    return Number.isNaN(date.getTime())
        ? value
        : new Intl.DateTimeFormat(locale.value, { dateStyle: "medium", timeStyle: "short" }).format(date);
}

function refresh() {
    load();
}

onMounted(load);
</script>

<template>
  <div class="space-y-4">
    <div v-if="userIdFilter != null" class="flex flex-wrap items-center gap-2 border-b border-border/60 pb-3 text-sm">
      <Button variant="ghost" size="sm" @click="backToUserDetail">
        <ArrowLeft class="size-3.5" />
        {{ t("admin.backToUserDetail") }}
      </Button>
      <span class="text-muted-foreground">{{ t("admin.conversationUserFilter", { userId: userIdFilter }) }}</span>
      <Button variant="ghost" size="sm" @click="clearUserFilter">
        {{ t("admin.clearFilter") }}
      </Button>
    </div>

    <div
      class="sticky top-14 z-20 -mx-4 flex flex-wrap items-center gap-2 border-b border-border/60 bg-background/90 px-4 py-2.5 backdrop-blur-sm sm:-mx-6 sm:px-6"
    >
      <form class="flex min-w-0 flex-1 items-center gap-2 sm:max-w-md" @submit.prevent="search">
        <Input v-model="keyword" :placeholder="t('admin.conversationSearchPlaceholder')" />
        <Button type="submit" variant="outline" size="sm">
          <Search class="size-3.5" />
          {{ t("admin.search") }}
        </Button>
        <Button v-if="keyword" type="button" variant="ghost" size="sm" @click="clearSearch">
          {{ t("admin.clearFilter") }}
        </Button>
      </form>
      <div class="ml-auto flex items-center gap-3 text-sm text-muted-foreground">
        <span>{{ t("admin.conversationCount", { count: total }) }}</span>
        <Button variant="outline" size="sm" :disabled="loading" @click="refresh">
          <Loader2 v-if="loading" class="size-3.5 animate-spin" />
          {{ t("common.refresh") }}
        </Button>
      </div>
    </div>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else-if="items.length">
      <div
        class="hidden grid-cols-[minmax(0,1fr)_7rem_10rem_6rem_4rem] gap-3 border-b border-border/60 px-3 py-2 text-xs font-medium uppercase tracking-wide text-muted-foreground md:grid"
      >
        <span>{{ t("admin.conversationColumnTitle") }}</span>
        <span>{{ t("admin.conversationColumnUser") }}</span>
        <span>{{ t("admin.conversationColumnUpdated") }}</span>
        <span>{{ t("admin.conversationColumnPinned") }}</span>
        <span class="text-right">{{ t("admin.actions") }}</span>
      </div>

      <div
        v-for="item in items"
        :key="item.id"
        class="row-hover grid cursor-pointer gap-3 rounded-md px-3 py-3 transition-colors md:grid-cols-[minmax(0,1fr)_7rem_10rem_6rem_4rem] md:items-center"
        @click="viewMessages(item.id)"
      >
        <div class="min-w-0">
          <div class="flex items-center gap-2">
            <MessageSquare class="size-4 shrink-0 text-muted-foreground" />
            <span class="truncate text-sm font-medium">{{ item.title }}</span>
          </div>
          <p class="mt-1 truncate font-mono text-xs text-muted-foreground">ID: {{ item.id }}</p>
        </div>
        <button
          type="button"
          class="flex w-fit items-center gap-1 text-sm text-primary hover:underline"
          @click.stop="openUser(item.userId)"
        >
          <UserRound class="size-3.5" />
          #{{ item.userId }}
        </button>
        <span class="text-sm text-muted-foreground">{{ formatTime(item.updatedAt) }}</span>
        <span>
          <Badge v-if="item.pinned" variant="secondary" class="text-xs">{{ t("chat.pin") }}</Badge>
          <span v-else class="text-xs text-muted-foreground">—</span>
        </span>
        <Button
          size="sm"
          variant="outline"
          class="justify-self-start md:justify-self-end"
          @click.stop="viewMessages(item.id)"
        >
          {{ t("admin.conversationView") }}
        </Button>
      </div>
    </div>

    <p v-else class="py-10 text-center text-sm text-muted-foreground">
      {{ t("admin.conversationsEmpty") }}
    </p>

    <div v-if="total > PAGE_SIZE" class="flex items-center justify-between">
      <span class="text-xs text-muted-foreground">
        {{ page * PAGE_SIZE + 1 }}-{{ Math.min((page + 1) * PAGE_SIZE, total) }} / {{ total }}
      </span>
      <div class="flex gap-1">
        <Button size="icon-sm" variant="outline" :disabled="page <= 0" @click="prevPage">
          <ChevronLeft class="size-3.5" />
        </Button>
        <Button size="icon-sm" variant="outline" :disabled="page >= totalPages - 1" @click="nextPage">
          <ChevronRight class="size-3.5" />
        </Button>
      </div>
    </div>
  </div>
</template>
