<script setup lang="ts">
// App shell: global Ask bar + global Search overlay.
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef, watch } from "vue";
import { RouterView, RouterLink, useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { ArrowLeft, FileBarChart, Loader2, MessageSquare, Search, Send, Square, X } from "lucide-vue-next";
import { useAuthStore } from "@/stores/auth";
import { useChatStore } from "@/stores/chat";
import { marketApi } from "@/lib/services";
import type { Instrument } from "@/lib/types";
import { instrumentRegionKey, instrumentTypeKey, splitInstrumentId } from "@/lib/instrument";
import { useInfiniteScroll } from "@/lib/useInfiniteScroll";
import { Toaster } from "@/components/ui/sonner";
import { Badge } from "@/components/ui/badge";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { TooltipProvider, Tooltip, TooltipTrigger, TooltipContent } from "@/components/ui/tooltip";
import AppNavbar from "@/components/AppNavbar.vue";
import ChatPanel from "@/components/chat/ChatPanel.vue";
import ContextUsageBar from "@/components/chat/ContextUsageBar.vue";
import ModelSelector from "@/components/chat/ModelSelector.vue";
import GlobalBanner from "@/components/notification/GlobalBanner.vue";
import { useNotificationsStore } from "@/stores/notifications";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const chat = useChatStore();
const notifications = useNotificationsStore();

const isAgentRoute = computed(() => route.meta.agent === true);

const ALL_SEARCH_FILTERS = "ALL";
const SEARCH_TYPE_OPTIONS = ["STOCK", "FUND", "ETF", "INDEX", "BOND", "FUTURES", "CURRENCY", "CRYPTO"] as const;
const SEARCH_REGION_OPTIONS = ["CN", "US", "HK", "GLOBAL"] as const;

// Show announcement banners once authenticated, outside the admin shell (which has its own layout).
const showBanner = computed(() => {
    if (!auth.ready) {
        return false;
    }
    if (!auth.isAuthenticated) {
        return false;
    }
    if (route.meta.public || route.meta.hideShell) {
        return false;
    }
    return !route.path.startsWith("/admin");
});

const showNavbar = computed(() => {
    if (!auth.ready) {
        return false;
    }
    if (!auth.isAuthenticated) {
        return false;
    }
    if (route.meta.public || route.meta.hideShell) {
        return false;
    }
    return !route.path.startsWith("/admin");
});

const showBackButton = computed(() => {
    if (!auth.ready) {
        return false;
    }
    if (!auth.isAuthenticated) {
        return false;
    }
    if (route.meta.public || route.meta.hideShell) {
        return false;
    }
    if (route.path.startsWith("/admin")) {
        return false;
    }
    return !isAgentRoute.value;
});

const showChatPanel = computed(() => {
    if (!auth.ready) {
        return false;
    }
    if (!auth.isAuthenticated) {
        return false;
    }
    if (route.meta.public || route.meta.hideShell) {
        return false;
    }
    if (route.path.startsWith("/admin")) {
        return false;
    }
    return !isAgentRoute.value;
});
const isMobileViewport = ref(false);
const renderChatPanel = ref(false);
const mobileChatOpen = ref(false);
let chatPanelHideTimer: ReturnType<typeof setTimeout> | undefined;

const showDesktopChatPanel = computed(() => showChatPanel.value && !isMobileViewport.value);
const showMobileChatButton = computed(() => showChatPanel.value && isMobileViewport.value);

watch(
    showDesktopChatPanel,
    (visible) => {
        if (chatPanelHideTimer) {
            clearTimeout(chatPanelHideTimer);
            chatPanelHideTimer = undefined;
        }
        if (visible) {
            renderChatPanel.value = true;
            return;
        }
        chatPanelHideTimer = setTimeout(() => {
            renderChatPanel.value = false;
            chatPanelHideTimer = undefined;
        }, 300);
    },
    { immediate: true },
);

watch(showChatPanel, (visible) => {
    if (!visible) {
        mobileChatOpen.value = false;
    }
});

watch(isMobileViewport, (mobile) => {
    if (!mobile) {
        mobileChatOpen.value = false;
    }
});

// -- Ask bar --
const askInput = ref("");
const inputFocused = ref(false);
const askComposing = shallowRef(false);
// The Ask bar is a multi-line textarea that grows with its content up to a cap, then scrolls.
const askInputEl = ref<HTMLTextAreaElement | null>(null);
const ASK_INPUT_MAX_HEIGHT = 140;
const ASK_COMPOSITION_GUARD_MS = 120;
let askCompositionEndedAt = 0;

const showAskBar = computed(() => {
    if (!auth.ready) {
        return false;
    }
    if (!auth.isAuthenticated) {
        return false;
    }
    if (route.meta.public || route.meta.hideShell) {
        return false;
    }
    return !route.path.startsWith("/admin");
});

const selectedContextWindow = computed(() => chat.selectedModel?.contextWindow ?? 0);
const copyrightYear = new Date().getFullYear();

// Resizes the textarea to fit its content (capped at ASK_INPUT_MAX_HEIGHT, after which it scrolls).
// Resetting to 'auto' first lets the box shrink back when text is removed.
function resizeAskInput() {
    const el = askInputEl.value;
    if (!el) {
        return;
    }
    el.style.height = "auto";
    el.style.height = `${Math.min(el.scrollHeight, ASK_INPUT_MAX_HEIGHT)}px`;
}

async function submitAsk() {
    const q = askInput.value.trim();
    if (!q || chat.sending) {
        return;
    }
    askInput.value = "";
    inputFocused.value = false;
    // Collapse the grown textarea back to a single row after the value clears.
    await nextTick();
    resizeAskInput();
    dispatchQuestion(q);
}

function submitAskFromKeyboard(event: KeyboardEvent) {
    if (event.isComposing || askComposing.value || event.key === "Process" || recentlyEndedAskComposition()) {
        return;
    }
    event.preventDefault();
    submitAsk();
}

function finishAskComposition() {
    askComposing.value = false;
    askCompositionEndedAt = window.performance.now();
}

function recentlyEndedAskComposition(): boolean {
    return window.performance.now() - askCompositionEndedAt < ASK_COMPOSITION_GUARD_MS;
}

// Shared by the Ask bar submit and the preset buttons. The mounted ChatPanel consumes the pending
// question in-place, so users can ask from any page without being routed away.
function dispatchQuestion(question: string, context?: string) {
    chat.submit(question, context);
}

// Context-aware analysis preset. On an instrument detail page it analyzes that instrument (the entry
// point moved here from the page's title row); elsewhere it asks for a full portfolio report.
const onInstrumentPage = computed(() => route.name === "instrument");

const analysisLabel = computed(() => (onInstrumentPage.value ? t("chat.analyzeThis") : t("chat.analysisReport")));

function askAnalysis() {
    if (chat.sending) {
        return;
    }
    if (onInstrumentPage.value) {
        const id = String(route.params.instrumentId ?? "");
        const name = splitInstrumentId(id).code || id;
        dispatchQuestion(t("instrument.analyzePrompt", { name }), `${name} (${id})`);
    } else {
        dispatchQuestion(t("chat.reportPreset"));
    }
}

function goBack() {
    if (window.history.state?.back) {
        router.back();
        return;
    }
    router.push({ name: "agent" });
}

function updateViewportMode() {
    isMobileViewport.value = window.matchMedia("(max-width: 767px)").matches;
}

// -- Search overlay --
const searchOpen = ref(false);
const searchQuery = ref("");
const searchTypeFilter = ref(ALL_SEARCH_FILTERS);
const searchRegionFilter = ref(ALL_SEARCH_FILTERS);
const searchResults = ref<Instrument[]>([]);
const searching = ref(false);
const searchHasMore = ref(false);
const searchScroll = ref<HTMLElement | null>(null);
const searchSentinel = ref<HTMLElement | null>(null);
const SEARCH_PAGE_SIZE = 30;
let searchOffset = 0;
let searchDebounce: ReturnType<typeof setTimeout> | undefined;

function openSearch() {
    searchOpen.value = true;
    searchQuery.value = "";
    searchTypeFilter.value = ALL_SEARCH_FILTERS;
    searchRegionFilter.value = ALL_SEARCH_FILTERS;
    resetSearch();
}

function resetSearch() {
    searchResults.value = [];
    searchOffset = 0;
    searchHasMore.value = false;
}

function closeSearch() {
    searchOpen.value = false;
}

async function fetchSearchPage() {
    const kw = searchQuery.value.trim();
    if (!kw) {
        return;
    }
    searching.value = true;
    try {
        const page =
            (await marketApi.search(kw, {
                offset: searchOffset,
                limit: SEARCH_PAGE_SIZE,
                ...(searchTypeFilter.value !== ALL_SEARCH_FILTERS ? { type: searchTypeFilter.value } : {}),
                ...(searchRegionFilter.value !== ALL_SEARCH_FILTERS ? { region: searchRegionFilter.value } : {}),
            })) ?? [];
        if (searchOffset === 0) {
            searchResults.value = page;
        } else {
            searchResults.value = [...searchResults.value, ...page];
        }
        searchOffset += page.length;
        searchHasMore.value = page.length === SEARCH_PAGE_SIZE;
    } catch {
        if (searchOffset === 0) {
            searchResults.value = [];
        }
        searchHasMore.value = false;
    } finally {
        searching.value = false;
    }
}

function onSearchInput() {
    if (searchDebounce) {
        clearTimeout(searchDebounce);
    }
    searchDebounce = setTimeout(() => {
        const kw = searchQuery.value.trim();
        if (!kw) {
            resetSearch();
            return;
        }
        resetSearch();
        fetchSearchPage();
    }, 300);
}

function onSearchFilterChange() {
    const kw = searchQuery.value.trim();
    if (!kw) {
        resetSearch();
        return;
    }
    resetSearch();
    fetchSearchPage();
}

useInfiniteScroll({
    sentinel: searchSentinel,
    hasMore: searchHasMore,
    root: searchScroll,
    onLoadMore: fetchSearchPage,
});

// Listen for global search trigger events from any page.
function handleOpenSearch() {
    openSearch();
}

onMounted(() => {
    auth.init();
    updateViewportMode();
    window.addEventListener("resize", updateViewportMode);
    window.addEventListener("stoxio:open-search", handleOpenSearch);
    window.addEventListener("keydown", handleKeydown);
});

watch(
    () => auth.ready && auth.isAuthenticated,
    (ready) => {
        if (ready) {
            notifications.refresh();
            chat.loadModels();
        }
    },
);

onUnmounted(() => {
    if (chatPanelHideTimer) {
        clearTimeout(chatPanelHideTimer);
    }
    window.removeEventListener("resize", updateViewportMode);
    window.removeEventListener("stoxio:open-search", handleOpenSearch);
    window.removeEventListener("keydown", handleKeydown);
});

function handleKeydown(e: KeyboardEvent) {
    if ((e.metaKey || e.ctrlKey) && e.key === "k") {
        e.preventDefault();
        openSearch();
    }
    if (e.key === "Escape" && searchOpen.value) {
        closeSearch();
    }
}
</script>

<template>
  <TooltipProvider :delay-duration="300">
    <div class="flex h-dvh flex-col">
      <div v-if="showBanner" class="sticky top-0 z-30">
        <GlobalBanner />
      </div>
      <AppNavbar v-if="showNavbar" />
      <div class="flex min-h-0 flex-1">
        <div
          class="hidden shrink-0 overflow-hidden transition-[width] duration-300 ease-in-out md:block"
          :style="{ width: showDesktopChatPanel ? 'clamp(20rem, 26vw, 30rem)' : '0rem' }"
          :aria-hidden="!showDesktopChatPanel"
        >
          <ChatPanel v-if="renderChatPanel" v-show="showDesktopChatPanel" mode="side" />
        </div>
        <div class="min-h-0 min-w-0 flex-1">
          <RouterView v-slot="{ Component }">
            <component :is="Component" />
          </RouterView>
        </div>
      </div>
    </div>
    <Toaster />

    <!-- Global floating Ask bar -->
    <Transition name="ask-bar">
      <div
        v-if="showAskBar"
        class="fixed bottom-[calc(1rem+env(safe-area-inset-bottom))] left-1/2 z-40 w-[calc(100%-2rem)] -translate-x-1/2 transition-all duration-300"
        :class="inputFocused ? 'max-w-2xl' : 'max-w-lg'"
      >
        <div class="flex items-stretch gap-2">
          <form
            class="flex min-w-0 flex-1 items-center gap-1.5 rounded-xl border border-border/60 bg-background/80 px-3 py-1.5 shadow-xl backdrop-blur-xl transition-[border-color,box-shadow,background-color]"
            :class="inputFocused ? 'border-primary/30 bg-background/90 ring-1 ring-primary/20' : ''"
            @submit.prevent="submitAsk"
          >
            <!-- Context-aware analysis preset -->
            <Tooltip>
              <TooltipTrigger as-child>
                <button
                  type="button"
                  class="hover-surface flex size-7 shrink-0 items-center justify-center rounded-lg text-muted-foreground transition-colors disabled:opacity-40"
                  :aria-label="analysisLabel"
                  :disabled="chat.sending"
                  @click="askAnalysis"
                >
                  <FileBarChart class="size-4" />
                </button>
              </TooltipTrigger>
              <TooltipContent>{{ analysisLabel }}</TooltipContent>
            </Tooltip>
            <!-- Multi-line input -->
            <textarea
              ref="askInputEl"
              v-model="askInput"
              rows="1"
              class="max-h-35 min-w-0 flex-1 resize-none self-center bg-transparent text-base leading-relaxed text-foreground outline-none placeholder:text-muted-foreground md:text-sm"
              :placeholder="t('common.askPlaceholder')"
              :disabled="chat.sending"
              @focus="inputFocused = true"
              @blur="inputFocused = false"
              @input="resizeAskInput"
              @compositionstart="askComposing = true"
              @compositionend="finishAskComposition"
              @keydown.enter.exact="submitAskFromKeyboard"
            />
            <!-- Context usage ring -->
            <ContextUsageBar :tokens="chat.contextTokens" :context-window="selectedContextWindow" />
            <!-- Submit / stop -->
            <Tooltip v-if="chat.sending">
              <TooltipTrigger as-child>
                <button
                  type="button"
                  class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-muted text-foreground transition-colors hover:bg-muted/70"
                  :aria-label="t('chat.stop')"
                  @click="chat.stop()"
                >
                  <Square class="size-3" />
                </button>
              </TooltipTrigger>
              <TooltipContent>{{ t("chat.stop") }}</TooltipContent>
            </Tooltip>
            <button
              v-else
              type="submit"
              class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary text-primary-foreground transition-colors hover:opacity-90 disabled:opacity-40"
              :disabled="!askInput.trim() || !chat.modelResourceId || chat.modelUnavailable"
            >
              <Send class="size-3.5" />
            </button>
          </form>
          <div v-if="chat.models.length > 1 || chat.modelUnavailable" class="flex shrink-0">
            <ModelSelector class="h-full" />
          </div>
        </div>
        <footer
          class="mx-auto mt-2 flex w-fit max-w-full flex-col items-center justify-center gap-1 rounded-2xl bg-background/70 px-3 py-1 text-center text-[10px] text-muted-foreground shadow-lg backdrop-blur-xl sm:flex-row sm:gap-2 sm:rounded-full"
        >
          <span>{{ t("app.disclaimer") }}</span>
          <span class="hidden text-muted-foreground/50 sm:inline">/</span>
          <span>
            {{ t("app.footerCopyright", { year: copyrightYear }) }}
            <a href="https://www.lamprism.com" target="_blank" rel="noopener noreferrer" class="hover:underline"
              >Lamprism</a
            >. {{ t("app.footerRights") }}
          </span>
        </footer>
      </div>
    </Transition>

    <!-- Floating back button on sub-pages. Kept inside the Transition (single child), so it uses a
       native title/aria-label rather than the Tooltip component. -->
    <Transition name="back-btn">
      <button
        v-if="showBackButton"
        class="fixed bottom-[calc(7rem+env(safe-area-inset-bottom))] left-4 z-40 flex size-10 items-center justify-center rounded-full border border-border/60 bg-background/95 shadow-lg backdrop-blur-md transition-all hover:bg-accent hover:shadow-xl md:bottom-6 md:left-6"
        :aria-label="t('instrument.back')"
        :title="t('instrument.back')"
        @click="goBack"
      >
        <ArrowLeft class="size-5" />
      </button>
    </Transition>

    <Transition name="back-btn">
      <button
        v-if="showMobileChatButton && !mobileChatOpen"
        class="fixed bottom-[calc(10rem+env(safe-area-inset-bottom))] left-4 z-40 flex size-10 items-center justify-center rounded-full border border-border/60 bg-background/95 shadow-lg backdrop-blur-md transition-all hover:bg-accent hover:shadow-xl md:hidden"
        :aria-label="t('chat.askAdvisor')"
        :title="t('chat.askAdvisor')"
        @click="mobileChatOpen = true"
      >
        <MessageSquare class="size-5" />
      </button>
    </Transition>

    <Teleport to="body">
      <Transition name="overlay">
        <div
          v-if="mobileChatOpen"
          class="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm md:hidden"
          @click="mobileChatOpen = false"
        />
      </Transition>
      <Transition name="mobile-chat-drawer">
        <aside
          v-if="mobileChatOpen"
          class="fixed inset-y-0 left-0 z-50 flex w-[min(92vw,30rem)] flex-col bg-background md:hidden"
        >
          <div class="flex h-11 shrink-0 items-center justify-end border-b border-border/40 px-2">
            <button
              class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground transition-colors"
              :aria-label="t('common.close')"
              :title="t('common.close')"
              @click="mobileChatOpen = false"
            >
              <X class="size-4" />
            </button>
          </div>
          <ChatPanel mode="side" embedded />
        </aside>
      </Transition>
    </Teleport>

    <!-- Global Search overlay -->
    <Teleport to="body">
      <Transition name="overlay">
        <div v-if="searchOpen" class="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm" @click="closeSearch" />
      </Transition>
      <Transition name="slide-down">
        <div
          v-if="searchOpen"
          class="fixed left-1/2 top-[max(1rem,env(safe-area-inset-top))] z-50 max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-lg -translate-x-1/2 overflow-hidden rounded-xl border border-border bg-popover"
        >
          <div class="flex items-center gap-3 border-b border-border px-4 py-3">
            <Search class="size-4 shrink-0 text-muted-foreground" />
            <input
              v-model="searchQuery"
              class="flex-1 bg-transparent text-sm text-foreground outline-none placeholder:text-muted-foreground"
              :placeholder="t('market.searchPlaceholder')"
              autofocus
              @input="onSearchInput"
              @keydown.escape="closeSearch"
            />
            <Loader2 v-if="searching" class="size-4 animate-spin text-muted-foreground" />
          </div>
          <div class="grid gap-2 border-b border-border/60 px-4 py-3 sm:grid-cols-2">
            <Select v-model="searchTypeFilter" @update:model-value="onSearchFilterChange">
              <SelectTrigger class="h-9">
                <SelectValue :placeholder="t('market.filters.allTypes')">
                  {{
                    searchTypeFilter === ALL_SEARCH_FILTERS
                      ? t("market.filters.allTypes")
                      : t(instrumentTypeKey(searchTypeFilter))
                  }}
                </SelectValue>
              </SelectTrigger>
              <SelectContent>
                <SelectItem :value="ALL_SEARCH_FILTERS">{{ t("market.filters.allTypes") }}</SelectItem>
                <SelectItem v-for="option in SEARCH_TYPE_OPTIONS" :key="option" :value="option">
                  {{ t(instrumentTypeKey(option)) }}
                </SelectItem>
              </SelectContent>
            </Select>
            <Select v-model="searchRegionFilter" @update:model-value="onSearchFilterChange">
              <SelectTrigger class="h-9">
                <SelectValue :placeholder="t('market.filters.allRegions')">
                  {{
                    searchRegionFilter === ALL_SEARCH_FILTERS
                      ? t("market.filters.allRegions")
                      : t(instrumentRegionKey(searchRegionFilter))
                  }}
                </SelectValue>
              </SelectTrigger>
              <SelectContent>
                <SelectItem :value="ALL_SEARCH_FILTERS">{{ t("market.filters.allRegions") }}</SelectItem>
                <SelectItem v-for="option in SEARCH_REGION_OPTIONS" :key="option" :value="option">
                  {{ t(instrumentRegionKey(option)) }}
                </SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div ref="searchScroll" class="max-h-[50dvh] overflow-y-auto p-2">
            <RouterLink
              v-for="r in searchResults"
              :key="r.id"
              :to="{ name: 'instrument', params: { instrumentId: r.id } }"
              class="row-hover flex w-full items-center gap-3 rounded-lg px-3 py-2 text-left"
              @click="closeSearch"
            >
              <div class="min-w-0 flex-1">
                <div class="text-sm font-semibold">{{ r.code }}</div>
                <div class="truncate text-xs text-muted-foreground">{{ r.name }}</div>
              </div>
              <div class="flex shrink-0 items-center gap-1">
                <Badge variant="secondary" class="text-[10px]">{{ t(instrumentTypeKey(r.type)) }}</Badge>
                <Badge variant="outline" class="text-[10px]">{{ t(instrumentRegionKey(r.region)) }}</Badge>
              </div>
            </RouterLink>
            <!-- Infinite-scroll sentinel: loads the next page when it scrolls into view. -->
            <div v-if="searchHasMore" ref="searchSentinel" class="flex justify-center py-3">
              <Loader2 v-if="searching" class="size-4 animate-spin text-muted-foreground" />
            </div>
            <p
              v-if="searchQuery && !searchResults.length && !searching"
              class="py-6 text-center text-sm text-muted-foreground"
            >
              {{ t("market.noMatches") }}
            </p>
            <p v-if="!searchQuery" class="py-6 text-center text-sm text-muted-foreground">
              {{ t("market.startTyping") }}
            </p>
          </div>
        </div>
      </Transition>
    </Teleport>
  </TooltipProvider>
</template>

<style>
/* Material standard easing: natural deceleration */
.sidebar-fade-enter-active,
.sidebar-fade-leave-active {
  transition: opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.sidebar-fade-enter-from,
.sidebar-fade-leave-to {
  opacity: 0;
}
.sidebar-slide-enter-active,
.sidebar-slide-leave-active {
  transition:
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1),
    transform 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.sidebar-slide-enter-from,
.sidebar-slide-leave-to {
  opacity: 0;
  transform: translateX(-8px);
}
.content-fade-enter-active,
.content-fade-leave-active {
  transition: opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.content-fade-enter-from,
.content-fade-leave-to {
  opacity: 0;
}
.ask-bar-enter-active,
.ask-bar-leave-active {
  transition:
    transform 0.25s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.ask-bar-enter-from,
.ask-bar-leave-to {
  transform: translate(-50%, 16px);
  opacity: 0;
}
.slide-down-enter-active,
.slide-down-leave-active {
  transition:
    transform 0.2s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.2s cubic-bezier(0.4, 0, 0.2, 1);
}
.slide-down-enter-from,
.slide-down-leave-to {
  transform: translate(-50%, -8px);
  opacity: 0;
}
.overlay-enter-active,
.overlay-leave-active {
  transition: opacity 0.15s cubic-bezier(0.4, 0, 0.2, 1);
}
.overlay-enter-from,
.overlay-leave-to {
  opacity: 0;
}
.back-btn-enter-active,
.back-btn-leave-active {
  transition:
    transform 0.25s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.back-btn-enter-from,
.back-btn-leave-to {
  transform: translateY(16px);
  opacity: 0;
}
.mobile-chat-drawer-enter-active,
.mobile-chat-drawer-leave-active {
  transition:
    transform 0.25s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.mobile-chat-drawer-enter-from,
.mobile-chat-drawer-leave-to {
  transform: translateX(-16px);
  opacity: 0;
}
</style>
