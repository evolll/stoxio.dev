<script setup lang="ts">
import { computed, nextTick, onMounted, ref, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import {
    Loader2,
    MessageSquarePlus,
    MoreHorizontal,
    PanelLeftClose,
    PanelLeftOpen,
    Pencil,
    Pin,
    PinOff,
    Trash2,
    X,
} from "lucide-vue-next";
import { advisorApi, creditApi } from "@/lib/services";
import type { AiCreditUserOverview, ConversationView, Page } from "@/lib/types";
import CreditBalanceIndicator from "@/components/chat/CreditBalanceIndicator.vue";
import { useInfiniteScroll } from "@/lib/useInfiniteScroll";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
    Dialog,
    DialogContent,
    DialogDescription,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog";

defineOptions({ inheritAttrs: false });

const props = defineProps<{
    activeId?: string;
    collapsed?: boolean;
    // Conversations currently generating an answer (server-driven); their rows show a spinner.
    generatingIds?: Set<string>;
}>();

const emit = defineEmits<{
    select: [id: string];
    newChat: [];
    toggle: [];
    // Raised after a conversation is deleted server-side, so the parent can clear the view if the
    // deleted conversation was the one being shown.
    deleted: [id: string];
}>();

const { t } = useI18n();

const HISTORY_PAGE_SIZE = 50;

const loading = shallowRef(true);
const conversations = ref<ConversationView[]>([]);
const titleHints = ref<Record<string, string>>({});
const nextPage = shallowRef(0);
const hasMore = shallowRef(false);
const listScroll = shallowRef<HTMLElement | null>(null);
const listSentinel = shallowRef<HTMLElement | null>(null);
const creditOverview = shallowRef<AiCreditUserOverview | null>(null);
const creditLoading = shallowRef(false);

// Newest by activity (the list is already sorted pinned-first then updatedAt-desc by the server);
// used by the empty-state "continue last conversation" prompt, which wants the most recent one.
const lastConversation = computed(
    () => [...conversations.value].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))[0] ?? null,
);

// -- Inline rename --
const renamingId = ref<string | null>(null);
const renameText = ref("");
const renameInput = ref<HTMLInputElement | null>(null);

// -- Delete confirmation --
const pendingDeleteId = ref<string | null>(null);
const pendingDeleteTitle = computed(() => {
    const conversation = conversations.value.find((c) => c.id === pendingDeleteId.value);
    return conversation ? displayTitle(conversation) : t("chat.untitled");
});

interface LoadOptions {
    silent?: boolean;
}

function displayTitle(conversation: ConversationView): string {
    const title = conversation.title.trim();
    return title || titleHints.value[conversation.id] || t("chat.untitled");
}

function applyTitleHint(id: string, title: string) {
    const normalized = title.trim();
    if (!normalized) {
        return;
    }
    titleHints.value = { ...titleHints.value, [id]: normalized };
    const existing = conversations.value.find((conversation) => conversation.id === id);
    if (existing) {
        if (!existing.title.trim()) {
            conversations.value = conversations.value.map((conversation) =>
                conversation.id === id ? { ...conversation, title: normalized } : conversation,
            );
        }
        return;
    }
    const now = new Date().toISOString();
    conversations.value = [
        {
            id,
            userId: 0,
            title: normalized,
            createdAt: now,
            updatedAt: now,
            pinned: false,
        },
        ...conversations.value,
    ];
}

function resolveTitles(items: ConversationView[]): ConversationView[] {
    let nextHints = titleHints.value;
    const result = items.map((conversation) => {
        if (conversation.title.trim()) {
            if (nextHints[conversation.id]) {
                const copy = { ...nextHints };
                delete copy[conversation.id];
                nextHints = copy;
            }
            return conversation;
        }
        const hint = nextHints[conversation.id];
        return hint ? { ...conversation, title: hint } : conversation;
    });
    titleHints.value = nextHints;
    return result;
}

function applyPage(page: Page<ConversationView>, append: boolean) {
    const resolved = resolveTitles(page.content);
    if (!append) {
        conversations.value = resolved;
    } else {
        const merged = [...conversations.value];
        const indexes = new Map(merged.map((conversation, index) => [conversation.id, index]));
        for (const conversation of resolved) {
            const index = indexes.get(conversation.id);
            if (index === undefined) {
                indexes.set(conversation.id, merged.length);
                merged.push(conversation);
            } else {
                merged[index] = conversation;
            }
        }
        conversations.value = merged;
    }
    nextPage.value = page.page + 1;
    hasMore.value = nextPage.value * page.size < page.total;
}

async function requestPage(pageNumber: number, append: boolean) {
    const page = await advisorApi.conversations(pageNumber, HISTORY_PAGE_SIZE);
    applyPage(page, append);
}

async function load(options: LoadOptions = {}) {
    if (!options.silent) {
        loading.value = true;
    }
    nextPage.value = 0;
    hasMore.value = false;
    try {
        await requestPage(0, false);
    } catch {
        // silently ignore - sidebar is non-critical
    } finally {
        if (!options.silent) {
            loading.value = false;
        }
    }
}

async function loadMore() {
    if (!hasMore.value) {
        return;
    }
    try {
        await requestPage(nextPage.value, true);
    } catch {
        hasMore.value = false;
    }
}

const { loading: loadingMore } = useInfiniteScroll({
    sentinel: listSentinel,
    hasMore,
    root: listScroll,
    onLoadMore: loadMore,
});

// -- Time-based grouping (ChatGPT-style) --
// Pinned conversations form their own top group; the rest are bucketed by last-activity day.
interface Group {
    key: string;
    label: string;
    items: ConversationView[];
}

function startOfToday(): number {
    const d = new Date();
    d.setHours(0, 0, 0, 0);
    return d.getTime();
}

const groups = computed<Group[]>(() => {
    const pinned: ConversationView[] = [];
    const today: ConversationView[] = [];
    const yesterday: ConversationView[] = [];
    const week: ConversationView[] = [];
    const older: ConversationView[] = [];

    const todayStart = startOfToday();
    const dayMs = 86_400_000;

    for (const c of conversations.value) {
        if (c.pinned) {
            pinned.push(c);
            continue;
        }
        const ts = new Date(c.updatedAt).getTime();
        if (ts >= todayStart) {
            today.push(c);
        } else if (ts >= todayStart - dayMs) {
            yesterday.push(c);
        } else if (ts >= todayStart - 6 * dayMs) {
            week.push(c);
        } else {
            older.push(c);
        }
    }

    const out: Group[] = [];
    if (pinned.length) {
        out.push({ key: "pinned", label: t("chat.group.pinned"), items: pinned });
    }
    if (today.length) {
        out.push({ key: "today", label: t("chat.group.today"), items: today });
    }
    if (yesterday.length) {
        out.push({ key: "yesterday", label: t("chat.group.yesterday"), items: yesterday });
    }
    if (week.length) {
        out.push({ key: "week", label: t("chat.group.previous7Days"), items: week });
    }
    if (older.length) {
        out.push({ key: "older", label: t("chat.group.older"), items: older });
    }
    return out;
});

// -- Actions --
async function togglePin(c: ConversationView) {
    const next = !c.pinned;
    try {
        await advisorApi.updateConversation(c.id, { pinned: next });
        await load();
    } catch {
        // ignore - non-critical
    }
}

function startRename(c: ConversationView) {
    renamingId.value = c.id;
    renameText.value = c.title;
    nextTick(() => renameInput.value?.focus());
}

function cancelRename() {
    renamingId.value = null;
    renameText.value = "";
}

async function confirmRename(c: ConversationView) {
    const title = renameText.value.trim();
    if (!title || title === c.title) {
        cancelRename();
        return;
    }
    cancelRename();
    try {
        await advisorApi.updateConversation(c.id, { title });
        await load();
    } catch {
        // ignore - non-critical
    }
}

function askDelete(id: string) {
    pendingDeleteId.value = id;
}

async function confirmDelete() {
    const id = pendingDeleteId.value;
    pendingDeleteId.value = null;
    if (!id) {
        return;
    }
    try {
        await advisorApi.deleteConversation(id);
        emit("deleted", id);
        await load();
    } catch {
        // ignore - non-critical
    }
}

async function loadCreditOverview() {
    creditLoading.value = true;
    try {
        creditOverview.value = await creditApi.overview();
    } catch {
        creditOverview.value = null;
    } finally {
        creditLoading.value = false;
    }
}

onMounted(() => {
    load();
    loadCreditOverview();
});

defineExpose({ load, applyTitleHint, lastConversation });
</script>

<template>
  <div v-bind="$attrs" class="flex h-full w-full flex-col overflow-hidden">
    <Transition name="sidebar-fade" mode="out-in">
      <!-- Collapsed: icon buttons -->
      <div v-if="collapsed" key="collapsed" class="flex w-full shrink-0 flex-col items-center gap-1 pt-3">
        <button
          class="hover-surface flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors"
          :title="t('chat.showHistory')"
          @click="emit('toggle')"
        >
          <PanelLeftOpen class="size-4" />
        </button>
        <button
          class="hover-surface flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors"
          :title="t('chat.newChat')"
          @click="emit('newChat')"
        >
          <MessageSquarePlus class="size-4" />
        </button>
        <!-- Collapsed-state hint that a generation is in progress somewhere. -->
        <Loader2 v-if="generatingIds?.size" class="mt-1 size-4 animate-spin text-primary" />
      </div>

      <!-- Expanded: full sidebar content -->
      <div v-else key="expanded" class="flex min-h-0 w-full flex-1 flex-col">
        <!-- Header -->
        <div class="flex items-center justify-between border-b border-border/40 px-3 py-3">
          <div class="flex items-center gap-1.5">
            <button
              class="hover-surface flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors"
              :title="t('chat.hideHistory')"
              @click="emit('toggle')"
            >
              <PanelLeftClose class="size-4" />
            </button>
            <h3 class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t("chat.history") }}
            </h3>
          </div>
          <button
            class="hover-surface flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors"
            :title="t('chat.newChat')"
            @click="emit('newChat')"
          >
            <MessageSquarePlus class="size-4" />
          </button>
        </div>

        <!-- Loading -->
        <div v-if="loading" class="flex flex-col gap-2 p-3">
          <div v-for="i in 5" :key="i" class="skeleton h-8 w-full rounded-lg" />
        </div>

        <!-- Empty -->
        <div v-else-if="conversations.length === 0" class="flex flex-1 items-center justify-center p-4">
          <p class="text-center text-xs text-muted-foreground">{{ t("chat.noHistory") }}</p>
        </div>

        <!-- Grouped list (ChatGPT-style: single-line titles, hover actions, time buckets) -->
        <div v-else ref="listScroll" class="min-h-0 flex-1 overflow-y-auto px-2 py-2">
          <div v-for="g in groups" :key="g.key" class="mb-2">
            <div
              class="flex items-center gap-1 px-2 py-1 text-[11px] font-medium uppercase tracking-wider text-muted-foreground"
            >
              <Pin v-if="g.key === 'pinned'" class="size-3" />
              {{ g.label }}
            </div>
            <div
              v-for="c in g.items"
              :key="c.id"
              class="group/item relative flex items-center rounded-lg transition-colors"
              :class="activeId === c.id ? 'bg-accent' : 'hover:bg-accent/50'"
            >
              <!-- Inline rename -->
              <input
                v-if="renamingId === c.id"
                ref="renameInput"
                v-model="renameText"
                class="w-full rounded-lg bg-background px-2.5 py-1.5 text-sm text-foreground outline-none ring-1 ring-primary/30"
                :placeholder="t('chat.renamePlaceholder')"
                @keydown.enter="confirmRename(c)"
                @keydown.esc="cancelRename"
                @blur="confirmRename(c)"
              />
              <!-- Normal row: title + generating spinner + hover menu -->
              <template v-else>
                <button
                  class="flex min-w-0 flex-1 items-center gap-1.5 px-2.5 py-1.5 text-left text-sm transition-colors"
                  :class="
                    activeId === c.id
                      ? 'font-medium text-foreground'
                      : 'text-muted-foreground group-hover/item:text-foreground'
                  "
                  @click="emit('select', c.id)"
                >
                  <span class="truncate">{{ displayTitle(c) }}</span>
                </button>
                <!-- Generating indicator: shown while this conversation is producing an answer (in any
                   tab or device). Stays visible on hover, alongside the actions menu. -->
                <Loader2 v-if="generatingIds?.has(c.id)" class="mr-1.5 size-3.5 shrink-0 animate-spin text-primary" />
                <DropdownMenu>
                  <DropdownMenuTrigger as-child>
                    <button
                      class="hover-surface mr-1 flex size-6 shrink-0 items-center justify-center rounded-md text-muted-foreground opacity-100 transition-opacity sm:opacity-0 sm:group-hover/item:opacity-100 data-[state=open]:opacity-100"
                      :aria-label="t('common.more')"
                      @click.stop
                    >
                      <MoreHorizontal class="size-4" />
                    </button>
                  </DropdownMenuTrigger>
                  <DropdownMenuContent align="end" class="w-40">
                    <DropdownMenuItem @select="togglePin(c)">
                      <PinOff v-if="c.pinned" class="size-4" />
                      <Pin v-else class="size-4" />
                      {{ c.pinned ? t("chat.unpin") : t("chat.pin") }}
                    </DropdownMenuItem>
                    <DropdownMenuItem @select="startRename(c)">
                      <Pencil class="size-4" />
                      {{ t("chat.rename") }}
                    </DropdownMenuItem>
                    <DropdownMenuItem variant="destructive" @select="askDelete(c.id)">
                      <Trash2 class="size-4" />
                      {{ t("chat.delete") }}
                    </DropdownMenuItem>
                  </DropdownMenuContent>
                </DropdownMenu>
              </template>
            </div>
          </div>
          <div v-if="hasMore" ref="listSentinel" class="flex justify-center py-3">
            <Loader2 v-if="loadingMore" class="size-4 animate-spin text-muted-foreground" />
          </div>
        </div>

        <!-- Credit status (ChatGPT-style sidebar footer) -->
        <div class="shrink-0 border-t border-border/40 p-2">
          <RouterLink :to="{ name: 'credits' }" class="block rounded-lg px-2 py-2 transition-colors hover:bg-accent/50">
            <CreditBalanceIndicator :balance="creditOverview?.balance ?? null" :loading="creditLoading" />
          </RouterLink>
        </div>
      </div>
    </Transition>
  </div>

  <!-- Delete confirmation -->
  <Dialog
    :open="pendingDeleteId !== null"
    @update:open="
      (v: boolean) => {
        if (!v) pendingDeleteId = null;
      }
    "
  >
    <DialogContent class="max-w-sm">
      <DialogHeader>
        <DialogTitle>{{ t("chat.deleteConfirmTitle") }}</DialogTitle>
        <DialogDescription>{{ t("chat.deleteConfirmDesc") }}</DialogDescription>
      </DialogHeader>
      <p class="truncate text-sm font-medium text-foreground">{{ pendingDeleteTitle }}</p>
      <DialogFooter>
        <button
          class="hover-surface flex items-center gap-1 rounded-md border border-border px-3 py-1.5 text-sm font-medium text-muted-foreground transition-colors"
          @click="pendingDeleteId = null"
        >
          <X class="size-3.5" />
          {{ t("common.cancel") }}
        </button>
        <button
          class="flex items-center gap-1 rounded-md bg-destructive px-3 py-1.5 text-sm font-medium text-destructive-foreground transition-opacity hover:opacity-90"
          @click="confirmDelete"
        >
          <Trash2 class="size-3.5" />
          {{ t("chat.delete") }}
        </button>
      </DialogFooter>
    </DialogContent>
  </Dialog>
</template>
