<script setup lang="ts">
import { onMounted, ref, shallowRef } from "vue";
import { useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { adminApi } from "@/lib/services";
import type { CollectionStatusVo, DataInstrumentVo, DataQuoteVo, DataNewsVo, DataMacroVo, Page } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { ChevronLeft, ChevronRight, Loader2 } from "lucide-vue-next";
import { instrumentRegionKey, instrumentTypeKey } from "@/lib/instrument";

const { t } = useI18n();
const router = useRouter();
const PAGE_SIZE = 25;

type Tab = "instruments" | "quotes" | "news" | "macro";
const tabs: { key: Tab; labelKey: string }[] = [
    { key: "instruments", labelKey: "admin.dataInstruments" },
    { key: "quotes", labelKey: "admin.dataQuotes" },
    { key: "news", labelKey: "admin.dataNews" },
    { key: "macro", labelKey: "admin.dataMacro" },
];
const activeTab = ref<Tab>("instruments");

const instruments = ref<DataInstrumentVo[]>([]);
const quotes = ref<DataQuoteVo[]>([]);
const news = ref<DataNewsVo[]>([]);
const macroData = ref<DataMacroVo[]>([]);
const loading = ref(false);
const error = ref("");
const page = ref(0);
const total = ref(0);
const totalPages = ref(0);
const activeQuote = shallowRef<DataQuoteVo | null>(null);
const activeMacro = shallowRef<DataMacroVo | null>(null);
const collectionStatus = shallowRef<CollectionStatusVo | null>(null);

const collectionItems = [
    { key: "lastQuoteTime", labelKey: "admin.lastQuote" },
    { key: "lastNewsTime", labelKey: "admin.lastNews" },
    { key: "lastMacroTime", labelKey: "admin.lastMacro" },
] as const;

function formatStatusTime(value: string | null | undefined): string {
    if (!value) {
        return t("admin.never");
    }
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

async function loadCollectionStatus() {
    try {
        collectionStatus.value = await adminApi.collectionStatus();
    } catch {
        collectionStatus.value = null;
    }
}

function openInstrument(item: DataInstrumentVo) {
    router.push({ name: "instrument", params: { instrumentId: item.code } });
}

function openQuote(item: DataQuoteVo) {
    activeQuote.value = item;
}

function openNews(item: DataNewsVo) {
    router.push({ name: "news-detail", params: { id: item.id } });
}

function openMacro(item: DataMacroVo) {
    activeMacro.value = item;
}

function items(): unknown[] {
    switch (activeTab.value) {
        case "instruments":
            return instruments.value;
        case "quotes":
            return quotes.value;
        case "news":
            return news.value;
        case "macro":
            return macroData.value;
    }
}

async function load() {
    loading.value = true;
    error.value = "";
    try {
        const tab = activeTab.value;
        let result: Page<unknown> | undefined;
        switch (tab) {
            case "instruments":
                result = (await adminApi.dataInstruments(page.value, PAGE_SIZE)) as unknown as Page<unknown>;
                instruments.value = (result?.content as DataInstrumentVo[]) ?? [];
                break;
            case "quotes":
                result = (await adminApi.dataQuotes(page.value, PAGE_SIZE)) as unknown as Page<unknown>;
                quotes.value = (result?.content as DataQuoteVo[]) ?? [];
                break;
            case "news":
                result = (await adminApi.dataNews(page.value, PAGE_SIZE)) as unknown as Page<unknown>;
                news.value = (result?.content as DataNewsVo[]) ?? [];
                break;
            case "macro":
                result = (await adminApi.dataMacro(page.value, PAGE_SIZE)) as unknown as Page<unknown>;
                macroData.value = (result?.content as DataMacroVo[]) ?? [];
                break;
        }
        total.value = result?.total ?? 0;
        totalPages.value = result?.totalPages ?? 0;
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

function switchTab(tab: Tab) {
    activeTab.value = tab;
    page.value = 0;
    load();
}

onMounted(() => {
    void loadCollectionStatus();
    void load();
});
</script>

<template>
  <div>
    <div v-if="collectionStatus" class="mb-4 grid gap-x-6 gap-y-3 sm:grid-cols-3">
      <div v-for="item in collectionItems" :key="item.key" class="border-l-2 border-primary/40 pl-3">
        <p class="text-xs text-muted-foreground">{{ t(item.labelKey) }}</p>
        <p class="mt-1 text-sm font-medium tabular-nums">{{ formatStatusTime(collectionStatus[item.key]) }}</p>
      </div>
    </div>

    <!-- Tab bar -->
    <div
      class="sticky top-14 z-20 -mx-4 mb-4 flex gap-1 overflow-x-auto border-b border-border/60 bg-background/90 px-4 backdrop-blur-sm sm:-mx-6 sm:px-6"
    >
      <button
        v-for="tab in tabs"
        :key="tab.key"
        type="button"
        class="shrink-0 border-b-2 px-3 py-2 text-sm font-medium transition-colors"
        :class="
          activeTab === tab.key
            ? 'border-primary text-foreground'
            : 'border-transparent text-muted-foreground hover:text-foreground'
        "
        @click="switchTab(tab.key)"
      >
        {{ t(tab.labelKey) }}
      </button>
    </div>

    <p v-if="error" class="mb-4 text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <!-- Instruments tab -->
    <div v-if="activeTab === 'instruments' && !loading" class="space-y-2">
      <div
        v-for="item in instruments"
        :key="item.code"
        class="row-hover flex cursor-pointer flex-wrap items-center gap-x-3 gap-y-1 rounded-md px-3 py-2.5 sm:px-4"
        @click="openInstrument(item)"
      >
        <code class="text-sm font-medium">{{ item.code }}</code>
        <span class="text-sm">{{ item.name }}</span>
        <Badge variant="secondary" class="text-[10px]">{{ t(instrumentTypeKey(item.type)) }}</Badge>
        <Badge variant="outline" class="text-[10px]">{{ t(instrumentRegionKey(item.region)) }}</Badge>
        <Badge v-if="item.watched" variant="secondary" class="ml-auto text-[10px]">watched</Badge>
      </div>
    </div>

    <!-- Quotes tab -->
    <div v-if="activeTab === 'quotes' && !loading" class="space-y-2">
      <div
        v-for="item in quotes"
        :key="`${item.code}-${item.tradeDate}`"
        class="row-hover flex cursor-pointer flex-wrap items-center gap-x-3 gap-y-1 rounded-md px-3 py-2.5 sm:px-4"
        @click="openQuote(item)"
      >
        <code class="text-sm font-medium">{{ item.code }}</code>
        <span class="text-sm tabular-nums">{{ item.last }}</span>
        <span class="text-xs tabular-nums" :class="item.changePercent >= 0 ? 'text-green-600' : 'text-red-600'"
          >{{ item.changePercent >= 0 ? "+" : "" }}{{ item.changePercent }}%</span
        >
        <Badge variant="outline" class="ml-auto text-[10px]">{{ item.tradeDate }}</Badge>
      </div>
    </div>

    <!-- News tab -->
    <div v-if="activeTab === 'news' && !loading" class="space-y-2">
      <div
        v-for="item in news"
        :key="`${item.id}-${item.title}`"
        class="row-hover cursor-pointer rounded-md px-4 py-2.5"
        @click="openNews(item)"
      >
        <div class="flex min-w-0 items-center gap-2">
          <span class="min-w-0 flex-1 truncate text-sm font-medium">{{ item.title }}</span>
          <Badge variant="secondary" class="shrink-0 text-[10px]">{{ item.category }}</Badge>
          <ChevronRight class="size-4 shrink-0 text-muted-foreground" />
        </div>
        <p class="mt-1 text-xs text-muted-foreground">
          {{ item.source }} · {{ new Date(item.publishedAt).toLocaleString() }}
        </p>
      </div>
    </div>

    <!-- Macro tab -->
    <div v-if="activeTab === 'macro' && !loading" class="space-y-2">
      <div
        v-for="item in macroData"
        :key="`${item.indicator}-${item.dataDate}`"
        class="row-hover flex cursor-pointer flex-wrap items-center gap-x-3 gap-y-1 rounded-md px-3 py-2.5 sm:px-4"
        @click="openMacro(item)"
      >
        <code class="text-sm font-medium">{{ item.indicator }}</code>
        <span class="text-sm tabular-nums">{{ item.value }}</span>
        <Badge variant="outline" class="text-[10px]">{{ t(instrumentRegionKey(item.region)) }}</Badge>
        <span class="ml-auto text-xs text-muted-foreground">{{ item.dataDate }}</span>
      </div>
    </div>

    <!-- Pagination -->
    <div v-if="total > PAGE_SIZE" class="mt-3 flex items-center justify-between">
      <span class="text-xs text-muted-foreground">
        {{ page * PAGE_SIZE + 1 }}-{{ Math.min((page + 1) * PAGE_SIZE, total) }} / {{ total }}
      </span>
      <div class="flex gap-1">
        <Button
          size="icon-sm"
          variant="outline"
          :disabled="page <= 0"
          @click="
            page--;
            load();
          "
        >
          <ChevronLeft class="size-3.5" />
        </Button>
        <Button
          size="icon-sm"
          variant="outline"
          :disabled="page >= totalPages - 1"
          @click="
            page++;
            load();
          "
        >
          <ChevronRight class="size-3.5" />
        </Button>
      </div>
    </div>

    <p v-if="!items().length && !loading" class="py-8 text-center text-muted-foreground">--</p>

    <Dialog :open="activeQuote != null" @update:open="(open) => !open && (activeQuote = null)">
      <DialogContent class="max-w-md">
        <DialogHeader>
          <DialogTitle>{{ t("admin.dataQuoteDetail") }}</DialogTitle>
        </DialogHeader>
        <div v-if="activeQuote" class="space-y-2 text-sm">
          <p class="font-mono text-base font-medium">{{ activeQuote.code }}</p>
          <p>{{ t("admin.dataTradeDate") }}: {{ activeQuote.tradeDate }}</p>
          <p>{{ t("admin.dataLast") }}: {{ activeQuote.last }} {{ activeQuote.currency ?? "" }}</p>
          <p>{{ t("admin.dataChangePercent") }}: {{ activeQuote.changePercent }}%</p>
        </div>
      </DialogContent>
    </Dialog>

    <Dialog :open="activeMacro != null" @update:open="(open) => !open && (activeMacro = null)">
      <DialogContent class="max-w-md">
        <DialogHeader>
          <DialogTitle>{{ t("admin.dataMacroDetail") }}</DialogTitle>
        </DialogHeader>
        <div v-if="activeMacro" class="space-y-2 text-sm">
          <p class="font-mono text-base font-medium">{{ activeMacro.indicator }}</p>
          <p>{{ t("admin.dataRegion") }}: {{ t(instrumentRegionKey(activeMacro.region)) }}</p>
          <p>{{ t("admin.dataValue") }}: {{ activeMacro.value }}</p>
          <p>{{ t("admin.dataDate") }}: {{ activeMacro.dataDate }}</p>
        </div>
      </DialogContent>
    </Dialog>
  </div>
</template>
