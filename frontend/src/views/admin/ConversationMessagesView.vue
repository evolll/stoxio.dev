<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { adminApi } from "@/lib/services";
import type { ChatMessageView, ContentBlock } from "@/lib/types";
import ChatHistoryPreview from "@/components/chat/ChatHistoryPreview.vue";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import {
    AlertTriangle,
    ArrowLeft,
    Bot,
    BrainCircuit,
    ChevronRight,
    Clock,
    FileText,
    GitBranch,
    Loader2,
    Search,
    UserRound,
    Wrench,
} from "lucide-vue-next";

type RoleFilter = "all" | "user" | "assistant";
type BlockFilter = "all" | "text" | "thinking" | "tool_call" | "tool_result";

const { t, locale } = useI18n();
const route = useRoute();
const router = useRouter();
const conversationId = computed(() => String(route.params.id));

const messages = ref<ChatMessageView[]>([]);
const loading = ref(false);
const error = ref("");
const keyword = ref("");
const roleFilter = ref<RoleFilter>("all");
const blockFilter = ref<BlockFilter>("all");
const visibleLimit = ref(100);

const filteredTrace = computed(() => {
    const query = keyword.value.trim().toLowerCase();
    return messages.value.filter((message) => {
        if (roleFilter.value !== "all" && message.role !== roleFilter.value) {
            return false;
        }
        if (blockFilter.value !== "all") {
            const blocks = blocksOf(message.content);
            if (!blocks.some((block) => block.type === blockFilter.value)) {
                return false;
            }
        }
        if (!query) {
            return true;
        }
        return contentText(message.content).toLowerCase().includes(query);
    });
});

const visibleTrace = computed(() => filteredTrace.value.slice(0, visibleLimit.value));
const hasMore = computed(() => filteredTrace.value.length > visibleLimit.value);

async function load() {
    loading.value = true;
    error.value = "";
    try {
        messages.value = (await adminApi.conversationMessages(conversationId.value)) ?? [];
        visibleLimit.value = 100;
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

function backToList() {
    router.push({ name: "admin-conversations" });
}

function showMore() {
    visibleLimit.value += 100;
}

function resetFilters() {
    keyword.value = "";
    roleFilter.value = "all";
    blockFilter.value = "all";
}

function blocksOf(content: ChatMessageView["content"]): ContentBlock[] {
    if (!content || typeof content === "string") {
        return [];
    }
    const candidate = Array.isArray(content) ? content : content.blocks;
    return Array.isArray(candidate) ? candidate : [];
}

function contentText(content: ChatMessageView["content"]): string {
    if (typeof content === "string") {
        return content;
    }
    return blocksOf(content)
        .flatMap((block) => [block.text, block.toolName, block.toolArgs, block.toolResult])
        .filter((value): value is string => Boolean(value))
        .join("\n");
}

function blockLabel(block: ContentBlock): string {
    if (block.type === "text") {
        return t("admin.messages.blockText");
    }
    if (block.type === "thinking") {
        return t("admin.messages.blockThinking");
    }
    if (block.type === "tool_call") {
        return `${t("admin.messages.blockToolCall")} · ${block.toolName ?? ""}`;
    }
    return `${t("admin.messages.blockToolResult")} · ${block.toolName ?? ""}`;
}

interface TraceEntry {
    type: "text" | "thinking" | "tool";
    label: string;
    body: string;
    args?: string;
    result?: string;
}

function traceEntries(content: ChatMessageView["content"]): TraceEntry[] {
    const blocks = blocksOf(content);
    const entries: TraceEntry[] = [];
    let index = 0;
    while (index < blocks.length) {
        const block = blocks[index];
        if (block.type === "text") {
            entries.push({ type: "text", label: blockLabel(block), body: block.text ?? "" });
        } else if (block.type === "thinking") {
            entries.push({ type: "thinking", label: blockLabel(block), body: block.text ?? "" });
        } else if (block.type === "tool_call") {
            const next = blocks[index + 1];
            if (next?.type === "tool_result") {
                entries.push({
                    type: "tool",
                    label: block.toolName ?? t("admin.messages.toolCall"),
                    body: `${block.toolArgs ?? ""}\n${next.toolResult ?? next.text ?? ""}`,
                    args: block.toolArgs,
                    result: next.toolResult ?? next.text,
                });
                index += 1;
            } else {
                entries.push({
                    type: "tool",
                    label: block.toolName ?? t("admin.messages.toolCall"),
                    body: block.toolArgs ?? "",
                    args: block.toolArgs,
                });
            }
        } else {
            entries.push({
                type: "tool",
                label: block.toolName ?? t("admin.messages.toolResult"),
                body: block.toolResult ?? block.text ?? "",
                result: block.toolResult ?? block.text,
            });
        }
        index += 1;
    }
    return entries;
}

function snippet(message: ChatMessageView): string {
    return contentText(message.content).replace(/\s+/g, " ").trim().slice(0, 160);
}

function formatTime(value: string): string {
    const date = new Date(value);
    return Number.isNaN(date.getTime())
        ? value
        : new Intl.DateTimeFormat(locale.value, { dateStyle: "medium", timeStyle: "medium" }).format(date);
}

onMounted(load);
</script>

<template>
  <div class="space-y-4">
    <div
      class="sticky top-14 z-20 -mx-4 border-b border-border/60 bg-background/90 px-4 py-3 backdrop-blur-sm sm:-mx-6 sm:px-6"
    >
      <div class="flex flex-wrap items-center gap-2">
        <Button variant="ghost" size="sm" @click="backToList">
          <ArrowLeft class="size-3.5" />
          {{ t("admin.messages.back") }}
        </Button>
        <div class="min-w-0 flex-1">
          <p class="truncate font-mono text-xs text-muted-foreground">{{ conversationId }}</p>
          <p class="text-sm font-medium">{{ t("admin.messages.count", { count: messages.length }) }}</p>
        </div>
      </div>

      <div class="mt-2 flex flex-wrap items-center gap-2">
        <div class="relative min-w-0 flex-1 sm:max-w-sm">
          <Search class="absolute left-2.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input v-model="keyword" class="pl-8" :placeholder="t('admin.messages.searchPlaceholder')" />
        </div>
        <Select v-model="roleFilter">
          <SelectTrigger class="h-9 w-32">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="all">{{ t("admin.messages.roleAll") }}</SelectItem>
            <SelectItem value="user">{{ t("admin.messages.roleUser") }}</SelectItem>
            <SelectItem value="assistant">{{ t("admin.messages.roleAssistant") }}</SelectItem>
          </SelectContent>
        </Select>
        <Select v-model="blockFilter">
          <SelectTrigger class="h-9 w-36">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="all">{{ t("admin.messages.blockAll") }}</SelectItem>
            <SelectItem value="text">{{ t("admin.messages.blockText") }}</SelectItem>
            <SelectItem value="thinking">{{ t("admin.messages.blockThinking") }}</SelectItem>
            <SelectItem value="tool_call">{{ t("admin.messages.blockToolCall") }}</SelectItem>
            <SelectItem value="tool_result">{{ t("admin.messages.blockToolResult") }}</SelectItem>
          </SelectContent>
        </Select>
        <Button variant="ghost" size="sm" @click="resetFilters">{{ t("admin.clearFilter") }}</Button>
      </div>
    </div>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="grid gap-5 xl:grid-cols-[minmax(0,1.15fr)_minmax(24rem,0.85fr)]">
      <!-- Normal chat preview. -->
      <section class="min-w-0">
        <h2 class="mb-3 text-base font-semibold">{{ t("admin.messages.previewTitle") }}</h2>
        <ChatHistoryPreview :history="messages" />
      </section>

      <!-- Trace panel: collapsible, icon-based events. -->
      <section class="min-w-0 xl:sticky xl:top-44 xl:max-h-[calc(100dvh-12rem)] xl:overflow-y-auto">
        <div class="mb-3 flex items-center justify-between gap-2">
          <h2 class="text-base font-semibold">{{ t("admin.messages.traceTitle") }}</h2>
          <span class="text-xs text-muted-foreground">{{ visibleTrace.length }} / {{ filteredTrace.length }}</span>
        </div>

        <div v-if="visibleTrace.length" class="space-y-1.5">
          <details
            v-for="msg in visibleTrace"
            :key="msg.id"
            class="group rounded-md bg-muted/20 transition-colors hover:bg-muted/35 open:bg-muted/30"
          >
            <summary
              class="flex cursor-pointer list-none items-start gap-2 rounded-md px-3 py-2.5 text-left [&::-webkit-details-marker]:hidden"
            >
              <ChevronRight
                class="mt-0.5 size-4 shrink-0 text-muted-foreground transition-transform group-open:rotate-90"
              />
              <UserRound v-if="msg.role === 'user'" class="mt-0.5 size-4 shrink-0 text-muted-foreground" />
              <Bot v-else class="mt-0.5 size-4 shrink-0 text-muted-foreground" />
              <div class="min-w-0 flex-1">
                <div class="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted-foreground">
                  <Clock class="size-3.5" />
                  <span>{{ formatTime(msg.createdAt) }}</span>
                  <span v-if="msg.onActivePath" class="inline-flex items-center gap-1 text-muted-foreground">
                    <GitBranch class="size-3" />
                    {{ t("admin.messages.onActivePath") }}
                  </span>
                  <span v-if="msg.usage?.incomplete" class="inline-flex items-center gap-1 text-muted-foreground">
                    <AlertTriangle class="size-3" />
                    {{ t("admin.messages.incomplete") }}
                  </span>
                </div>
                <p class="mt-1 line-clamp-2 whitespace-pre-wrap text-sm text-muted-foreground">
                  {{ snippet(msg) || "—" }}
                </p>
                <p v-if="msg.usage" class="mt-1 text-[10px] tabular-nums text-muted-foreground/70">
                  in {{ msg.usage.inputTokens ?? "—" }} · out {{ msg.usage.outputTokens ?? "—" }} · total
                  {{ msg.usage.totalTokens ?? "—" }}
                </p>
              </div>
            </summary>

            <div class="space-y-2 px-3 pb-3 pl-8">
              <details v-for="(entry, index) in traceEntries(msg.content)" :key="`${msg.id}-entry-${index}`">
                <summary
                  class="flex cursor-pointer list-none items-center gap-2 rounded-md px-2 py-1.5 text-xs text-muted-foreground transition-colors hover:bg-accent/40 [&::-webkit-details-marker]:hidden"
                >
                  <FileText v-if="entry.type === 'text'" class="size-3.5 shrink-0" />
                  <BrainCircuit v-else-if="entry.type === 'thinking'" class="size-3.5 shrink-0" />
                  <Wrench v-else class="size-3.5 shrink-0" />
                  <span class="truncate font-medium">{{ entry.label }}</span>
                  <span class="ml-auto truncate font-mono text-[10px] opacity-60">{{
                    entry.body.replace(/\s+/g, " ").slice(0, 48) || "—"
                  }}</span>
                </summary>
                <div v-if="entry.type === 'tool'" class="mt-1 space-y-2">
                  <div v-if="entry.args" class="rounded-md bg-muted/30 p-2.5">
                    <p class="mb-1 text-[10px] uppercase tracking-wide text-muted-foreground">
                      {{ t("admin.messages.toolArgs") }}
                    </p>
                    <pre class="overflow-x-auto whitespace-pre-wrap break-all font-mono text-xs leading-5">{{
                      entry.args
                    }}</pre>
                  </div>
                  <div v-if="entry.result" class="rounded-md bg-muted/30 p-2.5">
                    <p class="mb-1 text-[10px] uppercase tracking-wide text-muted-foreground">
                      {{ t("admin.messages.toolResult") }}
                    </p>
                    <pre class="overflow-x-auto whitespace-pre-wrap break-all font-mono text-xs leading-5">{{
                      entry.result
                    }}</pre>
                  </div>
                </div>
                <pre
                  v-else
                  class="mt-1 overflow-x-auto whitespace-pre-wrap break-all rounded-md bg-muted/30 px-3 py-2 font-mono text-xs leading-5"
                  >{{ entry.body || "—" }}</pre>
              </details>

              <details>
                <summary
                  class="flex cursor-pointer list-none items-center gap-2 rounded-md px-2 py-1.5 text-xs text-muted-foreground transition-colors hover:bg-accent/40 [&::-webkit-details-marker]:hidden"
                >
                  <GitBranch class="size-3.5" />
                  <span class="font-medium">{{ t("admin.messages.technicalInfo") }}</span>
                </summary>
                <div class="mt-1 space-y-2 rounded-md bg-muted/30 p-3">
                  <dl class="grid gap-x-6 gap-y-1 text-xs sm:grid-cols-2">
                    <div class="flex gap-2">
                      <dt class="shrink-0 text-muted-foreground">id</dt>
                      <dd class="break-all font-mono">{{ msg.id }}</dd>
                    </div>
                    <div class="flex gap-2">
                      <dt class="shrink-0 text-muted-foreground">parent</dt>
                      <dd class="break-all font-mono">{{ msg.parentId ?? "—" }}</dd>
                    </div>
                    <div class="flex gap-2">
                      <dt class="shrink-0 text-muted-foreground">activeChild</dt>
                      <dd class="break-all font-mono">{{ msg.activeChildId ?? "—" }}</dd>
                    </div>
                    <div class="flex gap-2">
                      <dt class="shrink-0 text-muted-foreground">onActivePath</dt>
                      <dd>{{ msg.onActivePath ? "true" : "false" }}</dd>
                    </div>
                  </dl>
                  <pre class="overflow-x-auto whitespace-pre-wrap break-all font-mono text-xs">{{
                    JSON.stringify(msg.content, null, 2)
                  }}</pre>
                </div>
              </details>
            </div>
          </details>
        </div>

        <p v-else class="py-8 text-center text-sm text-muted-foreground">
          {{ t("admin.messages.empty") }}
        </p>

        <div v-if="hasMore" class="mt-3 flex justify-center">
          <Button variant="outline" size="sm" @click="showMore">{{ t("credits.loadMore") }}</Button>
        </div>
      </section>
    </div>
  </div>
</template>
