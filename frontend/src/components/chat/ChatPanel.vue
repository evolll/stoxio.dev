<script setup lang="ts">
import { computed } from "vue";
import type { ComponentPublicInstance } from "vue";
import { useI18n } from "vue-i18n";
import { Check, ChevronLeft, ChevronRight, Menu, MessageSquare, MessageSquarePlus, Pencil, X } from "lucide-vue-next";
import { useChatStore } from "@/stores/chat";
import { useChatPanel } from "@/composables/useChatPanel";
import ConversationList from "@/components/chat/ConversationList.vue";
import EmptyState from "@/components/chat/EmptyState.vue";
import ChatMessageBubble from "@/components/chat/ChatMessageBubble.vue";
import DirectiveRenderer from "@/components/chat/DirectiveRenderer.vue";
import AgentProcessGroup from "@/components/chat/AgentProcessGroup.vue";
import AskForm from "@/components/chat/AskForm.vue";

const props = withDefaults(
    defineProps<{
        mode?: "main" | "side";
        embedded?: boolean;
    }>(),
    {
        mode: "main",
        embedded: false,
    },
);

const { t } = useI18n();
const chat = useChatStore();
const panel = useChatPanel();

const isSideMode = computed(() => props.mode === "side");
const rootClasses = computed(() =>
    isSideMode.value
        ? "relative flex h-full w-full shrink-0 flex-col overflow-hidden border-r border-border/40 bg-card/30"
        : "flex min-h-0 min-w-0 flex-1 flex-col",
);
const scrollClasses = computed(() =>
    isSideMode.value
        ? "min-h-0 flex-1 overflow-y-auto px-3 py-3"
        : "min-h-0 flex-1 overflow-y-auto px-6 py-4 md:px-12 lg:px-16",
);
const messageContainerClasses = computed(() => (isSideMode.value ? "space-y-4 pb-24" : "space-y-4"));

let boundHistoryInstance: InstanceType<typeof ConversationList> | null = null;
let boundScrollElement: HTMLElement | null = null;

function bindHistoryRef(instance: Element | ComponentPublicInstance | null) {
    if (instance) {
        boundHistoryInstance = instance as InstanceType<typeof ConversationList>;
        panel.historyRef.value = boundHistoryInstance;
        return;
    }
    if (panel.historyRef.value === boundHistoryInstance) {
        panel.historyRef.value = null;
    }
    boundHistoryInstance = null;
}

function bindScrollElement(element: Element | ComponentPublicInstance | null) {
    if (element instanceof HTMLElement) {
        boundScrollElement = element;
        panel.scrollEl.value = element;
        return;
    }
    if (panel.scrollEl.value === boundScrollElement) {
        panel.scrollEl.value = null;
    }
    boundScrollElement = null;
}
</script>

<template>
  <div :class="rootClasses">
    <div v-if="isSideMode && !props.embedded" class="flex h-11 shrink-0 items-center justify-between px-2">
      <button
        class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground transition-colors"
        :title="t('chat.history')"
        @click="panel.showHistory.value = !panel.showHistory.value"
      >
        <Menu class="size-4" />
      </button>
      <button
        class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground transition-colors"
        :title="t('chat.newChat')"
        @click="panel.newChat"
      >
        <MessageSquarePlus class="size-4" />
      </button>
    </div>

    <Transition name="sidebar-slide">
      <div
        v-if="isSideMode"
        v-show="panel.showHistory.value"
        class="absolute inset-0 z-20 border-r border-border/40 bg-background"
      >
        <ConversationList
          :ref="bindHistoryRef"
          class="h-full"
          :collapsed="false"
          :active-id="chat.conversationId"
          :generating-ids="chat.generatingIds"
          @select="panel.selectConversation"
          @new-chat="panel.newChat"
          @toggle="panel.showHistory.value = false"
          @deleted="panel.onConversationDeleted"
        />
      </div>
    </Transition>

    <div :ref="bindScrollElement" :class="scrollClasses" @scroll="panel.onScroll">
      <div class="flex min-h-full w-full flex-1 flex-col">
        <Transition name="content-fade" mode="out-in">
          <div v-if="!panel.hasMessages.value" key="empty" class="flex min-h-full flex-1 items-center justify-center">
            <EmptyState
              class="min-h-0 flex-1"
              @select="
                panel.input.value = $event;
                panel.send();
              "
            >
              <button
                v-if="panel.lastConversation.value"
                class="mx-auto mt-6 mb-24 flex w-full max-w-md items-center gap-3 rounded-xl border border-border bg-card p-4 text-left transition-colors hover:border-primary/30"
                @click="panel.continueLast()"
              >
                <div class="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10">
                  <MessageSquare class="size-4 text-primary" />
                </div>
                <div class="min-w-0 flex-1">
                  <p class="truncate text-base font-medium text-foreground">
                    {{ panel.lastConversation.value.title || t("chat.untitled") }}
                  </p>
                  <p class="mt-0.5 text-xs text-muted-foreground">{{ t("chat.continueConversation") }}</p>
                </div>
                <ChevronRight class="size-4 shrink-0 text-muted-foreground" />
              </button>
            </EmptyState>
          </div>

          <div v-else key="messages" :class="messageContainerClasses">
            <template v-for="(turn, turnIndex) in panel.turns.value" :key="turnIndex">
              <div class="group relative">
                <div v-if="panel.editingTurn.value === turnIndex" class="flex flex-col items-end gap-2">
                  <textarea
                    v-model="panel.editingText.value"
                    rows="3"
                    class="w-full resize-none rounded-2xl border border-primary/30 bg-background px-4 py-2.5 text-base leading-relaxed text-foreground outline-none focus:ring-1 focus:ring-primary/20"
                    :class="isSideMode ? 'max-w-full' : 'max-w-[75%]'"
                    @keydown.esc="panel.cancelEdit"
                  />
                  <div class="flex items-center gap-2">
                    <button
                      class="hover-surface flex items-center gap-1 rounded-full border border-border px-3 py-1 text-xs font-medium text-muted-foreground transition-colors"
                      @click="panel.cancelEdit"
                    >
                      <X class="size-3" />
                      {{ t("common.cancel") }}
                    </button>
                    <button
                      class="flex items-center gap-1 rounded-full bg-primary px-3 py-1 text-xs font-medium text-primary-foreground transition-opacity hover:opacity-90 disabled:opacity-40"
                      :disabled="!panel.editingText.value.trim()"
                      @click="panel.confirmEdit(turnIndex)"
                    >
                      <Check class="size-3" />
                      {{ t("chat.saveAndResend") }}
                    </button>
                  </div>
                </div>

                <template v-else>
                  <div v-if="panel.activeVersion(turn).userContext" class="mb-1 flex justify-end">
                    <span class="rounded-md bg-primary/10 px-2 py-0.5 text-[10px] font-medium text-primary">
                      {{ panel.activeVersion(turn).userContext }}
                    </span>
                  </div>
                  <ChatMessageBubble role="user" :text="panel.activeVersion(turn).userText" />
                  <div class="mt-1 flex items-center justify-end gap-2">
                    <div
                      v-if="turn.versions.length > 1"
                      class="flex items-center gap-1 text-[11px] text-muted-foreground"
                    >
                      <button
                        class="hover-surface rounded p-0.5 disabled:opacity-30"
                        :disabled="turn.active === 0"
                        :aria-label="t('chat.prevVersion')"
                        @click="panel.switchVersion(turnIndex, -1)"
                      >
                        <ChevronLeft class="size-3.5" />
                      </button>
                      <span class="tabular-nums">
                        {{ t("chat.versionIndicator", { current: turn.active + 1, total: turn.versions.length }) }}
                      </span>
                      <button
                        class="hover-surface rounded p-0.5 disabled:opacity-30"
                        :disabled="turn.active === turn.versions.length - 1"
                        :aria-label="t('chat.nextVersion')"
                        @click="panel.switchVersion(turnIndex, 1)"
                      >
                        <ChevronRight class="size-3.5" />
                      </button>
                    </div>
                    <button
                      v-if="!chat.sending"
                      class="hover-surface rounded-md p-1 text-muted-foreground opacity-0 transition-opacity group-hover:opacity-100"
                      :aria-label="t('chat.editMessage')"
                      :title="t('chat.editMessage')"
                      @click="panel.startEdit(turnIndex)"
                    >
                      <Pencil class="size-3" />
                    </button>
                  </div>
                </template>

                <div class="mt-2 space-y-3">
                  <template
                    v-for="(segment, segmentIndex) in panel.groupResponse(panel.activeVersion(turn).response)"
                    :key="segmentIndex"
                  >
                    <DirectiveRenderer
                      v-if="segment.kind === 'text'"
                      :text="segment.text"
                      :snapshots="segment.messageId ? panel.directiveSnapshots.value.get(segment.messageId) : undefined"
                      @open="panel.openSymbol"
                      @open-portfolio="panel.openPortfolio"
                      @open-link="panel.openLink"
                    />
                    <AskForm
                      v-else-if="segment.kind === 'ask'"
                      :ask-id="segment.ask.askId"
                      :questions="segment.ask.questions"
                      :answers="segment.ask.answers"
                      :pending="chat.sending"
                      @submit="panel.submitAnswer(segment.ask, $event)"
                    />
                    <AgentProcessGroup
                      v-else
                      class="mx-auto w-full max-w-[840px]"
                      :steps="segment.steps"
                      :running="chat.sending && turnIndex === panel.turns.value.length - 1"
                    />
                  </template>
                  <p
                    v-if="panel.responseHasText(turn) && !(chat.sending && turnIndex === panel.turns.value.length - 1)"
                    class="mx-auto w-full max-w-[840px] text-xs text-muted-foreground"
                  >
                    {{ t("chat.disclaimer") }}
                  </p>
                </div>
              </div>
            </template>
            <div v-if="!isSideMode" class="h-24" />
          </div>
        </Transition>
      </div>
    </div>
  </div>
</template>
