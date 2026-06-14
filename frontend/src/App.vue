<script setup lang="ts">
// App shell: global Ask bar + global Search overlay.
import {computed, onMounted, onUnmounted, ref} from 'vue'
import {RouterView, useRoute, useRouter} from 'vue-router'
import {useI18n} from 'vue-i18n'
import {ArrowLeft, Loader2, Search, Send} from 'lucide-vue-next'
import {useAuthStore} from '@/stores/auth'
import {useChatStore} from '@/stores/chat'
import {marketApi} from '@/lib/services'
import type {Instrument} from '@/lib/types'
import {useInfiniteScroll} from '@/lib/useInfiniteScroll'
import {Toaster} from '@/components/ui/sonner'
import {Badge} from '@/components/ui/badge'
import AppNavbar from '@/components/AppNavbar.vue'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const chat = useChatStore()

const showNavbar = computed(() => {
  if (!auth.isAuthenticated) {
      return false
  }
  if (route.meta.public || route.meta.hideShell) {
      return false
  }
  if (route.path.startsWith('/admin')) {
      return false
  }
  return true
})

const showBackButton = computed(() => {
  if (!auth.isAuthenticated) {
      return false
  }
  if (route.meta.public || route.meta.hideShell) {
      return false
  }
  if (route.path.startsWith('/admin')) {
      return false
  }
  if (route.name === 'agent') {
      return false
  }
  return true
})

// ── Ask bar ──
const askInput = ref('')
const inputFocused = ref(false)

const showAskBar = computed(() => {
  if (!auth.isAuthenticated) {
      return false
  }
  if (route.meta.public || route.meta.hideShell) {
      return false
  }
  if (route.path.startsWith('/admin')) {
      return false
  }
  return true
})

async function submitAsk() {
  const q = askInput.value.trim()
  if (!q || chat.sending) {
      return
  }
  askInput.value = ''
  inputFocused.value = false
  if (route.name === 'agent') {
    chat.submit(q)
  } else {
    sessionStorage.setItem('stoxio_pending_prompt', q)
    router.push({ name: 'agent' })
  }
}

// ── Search overlay ──
const searchOpen = ref(false)
const searchQuery = ref('')
const searchResults = ref<Instrument[]>([])
const searching = ref(false)
const searchHasMore = ref(false)
const searchScroll = ref<HTMLElement | null>(null)
const searchSentinel = ref<HTMLElement | null>(null)
const SEARCH_PAGE_SIZE = 30
let searchOffset = 0
let searchDebounce: ReturnType<typeof setTimeout> | undefined

function openSearch() {
  searchOpen.value = true
  searchQuery.value = ''
  resetSearch()
}

function resetSearch() {
  searchResults.value = []
  searchOffset = 0
  searchHasMore.value = false
}

function closeSearch() {
  searchOpen.value = false
}

async function fetchSearchPage() {
  const kw = searchQuery.value.trim()
  if (!kw) {
    return
  }
  searching.value = true
  try {
    const page = (await marketApi.search(kw, { offset: searchOffset, limit: SEARCH_PAGE_SIZE })) ?? []
    if (searchOffset === 0) {
      searchResults.value = page
    } else {
      searchResults.value = [...searchResults.value, ...page]
    }
    searchOffset += page.length
    searchHasMore.value = page.length === SEARCH_PAGE_SIZE
  } catch {
    if (searchOffset === 0) {
      searchResults.value = []
    }
    searchHasMore.value = false
  } finally {
    searching.value = false
  }
}

function onSearchInput() {
  if (searchDebounce) {
      clearTimeout(searchDebounce)
  }
  searchDebounce = setTimeout(() => {
    const kw = searchQuery.value.trim()
    if (!kw) {
      resetSearch()
      return
    }
    resetSearch()
    fetchSearchPage()
  }, 300)
}

useInfiniteScroll({
  sentinel: searchSentinel,
  hasMore: searchHasMore,
  root: searchScroll,
  onLoadMore: fetchSearchPage,
})

function selectResult(instrumentId: string) {
  closeSearch()
  router.push({ name: 'instrument', params: { instrumentId } })
}

// Listen for global search trigger events from any page.
function handleOpenSearch() { openSearch() }

onMounted(() => {
  window.addEventListener('stoxio:open-search', handleOpenSearch)
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  window.removeEventListener('stoxio:open-search', handleOpenSearch)
  window.removeEventListener('keydown', handleKeydown)
})

function handleKeydown(e: KeyboardEvent) {
  if ((e.metaKey || e.ctrlKey) && e.key === 'k') {
    e.preventDefault()
    openSearch()
  }
  if (e.key === 'Escape' && searchOpen.value) {
    closeSearch()
  }
}
</script>

<template>
  <div class="flex h-screen flex-col">
    <AppNavbar v-if="showNavbar" />
    <div class="min-h-0 flex-1">
      <RouterView />
    </div>
  </div>
  <Toaster />

  <!-- Global floating Ask bar -->
  <Transition name="ask-bar">
    <div
      v-if="showAskBar"
      class="fixed bottom-4 left-1/2 z-40 -translate-x-1/2 transition-all duration-300"
      :class="inputFocused ? 'w-full max-w-2xl' : 'w-full max-w-lg'"
    >
      <form
        class="flex items-center gap-2 rounded-xl border border-border/60 bg-background/95 px-4 py-2.5 shadow-lg backdrop-blur-md transition-shadow"
        :class="inputFocused ? 'shadow-xl border-primary/30 ring-1 ring-primary/20' : ''"
        @submit.prevent="submitAsk"
      >
        <input
          v-model="askInput"
          class="flex-1 bg-transparent text-sm text-foreground outline-none placeholder:text-muted-foreground"
          :placeholder="t('common.askPlaceholder')"
          :disabled="chat.sending"
          @focus="inputFocused = true"
          @blur="inputFocused = false"
        />
        <button
          type="submit"
          class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary text-primary-foreground transition-colors hover:opacity-90 disabled:opacity-40"
          :disabled="!askInput.trim() || chat.sending"
        >
          <Loader2 v-if="chat.sending" class="size-3.5 animate-spin" />
          <Send v-else class="size-3.5" />
        </button>
      </form>
      <p v-if="route.name === 'agent'" class="mt-1.5 text-center text-[10px] text-muted-foreground">
        Stoxio provides information only, not financial advice.
      </p>
    </div>
  </Transition>

  <!-- Floating back button on sub-pages -->
  <Transition name="back-btn">
    <button
      v-if="showBackButton"
      class="fixed bottom-6 left-6 z-40 flex size-10 items-center justify-center rounded-full border border-border/60 bg-background/95 shadow-lg backdrop-blur-md transition-all hover:bg-accent hover:shadow-xl"
      @click="router.back()"
    >
      <ArrowLeft class="size-5" />
    </button>
  </Transition>

  <!-- Global Search overlay -->
  <Teleport to="body">
    <Transition name="overlay">
      <div v-if="searchOpen" class="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm" @click="closeSearch" />
    </Transition>
    <Transition name="slide-down">
      <div
        v-if="searchOpen"
        class="fixed left-1/2 top-[10vh] z-50 w-full max-w-lg -translate-x-1/2 rounded-xl border border-border bg-popover"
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
        <div ref="searchScroll" class="max-h-[50vh] overflow-y-auto p-2">
          <button
            v-for="r in searchResults"
            :key="r.id"
            class="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-left hover:bg-accent"
            @click="selectResult(r.id)"
          >
            <div class="min-w-0 flex-1">
              <div class="text-sm font-semibold">{{ r.code }}</div>
              <div class="truncate text-xs text-muted-foreground">{{ r.name }}</div>
            </div>
            <Badge variant="secondary" class="text-[10px]">{{ r.type }}</Badge>
          </button>
          <!-- Infinite-scroll sentinel: loads the next page when it scrolls into view. -->
          <div v-if="searchHasMore" ref="searchSentinel" class="flex justify-center py-3">
            <Loader2 v-if="searching" class="size-4 animate-spin text-muted-foreground" />
          </div>
          <p v-if="searchQuery && !searchResults.length && !searching" class="py-6 text-center text-sm text-muted-foreground">
            {{ t('market.noMatches') }}
          </p>
          <p v-if="!searchQuery" class="py-6 text-center text-sm text-muted-foreground">
            {{ t('market.startTyping') }}
          </p>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style>
.ask-bar-enter-active,
.ask-bar-leave-active {
  transition: transform 0.3s cubic-bezier(0.16, 1, 0.3, 1),
              opacity 0.2s ease;
}
.ask-bar-enter-from,
.ask-bar-leave-to {
  transform: translate(-50%, 16px);
  opacity: 0;
}
.slide-down-enter-active,
.slide-down-leave-active {
  transition: transform 0.25s cubic-bezier(0.16, 1, 0.3, 1),
              opacity 0.25s cubic-bezier(0.16, 1, 0.3, 1);
}
.slide-down-enter-from,
.slide-down-leave-to {
  transform: translate(-50%, -8px);
  opacity: 0;
}
.overlay-enter-active,
.overlay-leave-active {
  transition: opacity 0.2s ease;
}
.overlay-enter-from,
.overlay-leave-to {
  opacity: 0;
}
.back-btn-enter-active,
.back-btn-leave-active {
  transition: transform 0.3s cubic-bezier(0.16, 1, 0.3, 1),
              opacity 0.2s ease;
}
.back-btn-enter-from,
.back-btn-leave-to {
  transform: translateY(16px);
  opacity: 0;
}
</style>
