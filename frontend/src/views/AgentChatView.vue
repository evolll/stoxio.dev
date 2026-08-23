<script setup lang="ts">
import { onMounted, onUnmounted, shallowRef } from "vue";
import type { ComponentPublicInstance } from "vue";
import { PanelLeftOpen } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import { useChatStore } from "@/stores/chat";
import { useChatPanel } from "@/composables/useChatPanel";
import ConversationList from "@/components/chat/ConversationList.vue";
import SidebarModeSwitch from "@/components/chat/SidebarModeSwitch.vue";
import ChatPanel from "@/components/chat/ChatPanel.vue";
import PortfolioSidebar from "@/components/chat/PortfolioSidebar.vue";
import PortfolioSummaryTrigger from "@/components/chat/PortfolioSummaryTrigger.vue";

defineOptions({ name: "AgentChatView" });

const chat = useChatStore();
const panel = useChatPanel({ lifecycle: false });
const { t } = useI18n();
const showSidebarHistory = shallowRef(false);
const showDesktopHistory = shallowRef(false);
const showDesktopPortfolio = shallowRef(false);
const viewportReady = shallowRef(false);
const mobileHistoryOpen = shallowRef(false);
const mobilePortfolioOpen = shallowRef(false);

function updateViewport() {
    showDesktopHistory.value = window.matchMedia("(min-width: 768px)").matches;
    showDesktopPortfolio.value = window.matchMedia("(min-width: 1024px)").matches;
    if (showDesktopHistory.value) {
        mobileHistoryOpen.value = false;
    }
    if (showDesktopPortfolio.value) {
        mobilePortfolioOpen.value = false;
    }
}

function openMobileHistory() {
    mobilePortfolioOpen.value = false;
    mobileHistoryOpen.value = true;
}

function toggleMobilePortfolio() {
    mobileHistoryOpen.value = false;
    mobilePortfolioOpen.value = !mobilePortfolioOpen.value;
}

function closeMobileHistory() {
    mobileHistoryOpen.value = false;
}

function startMobileChat() {
    panel.newChat();
    mobileHistoryOpen.value = false;
}

async function selectMobileConversation(id: string) {
    await panel.selectConversation(id);
    mobileHistoryOpen.value = false;
}

function bindHistoryRef(instance: Element | ComponentPublicInstance | null) {
    panel.historyRef.value = instance as InstanceType<typeof ConversationList> | null;
}

onMounted(() => {
    updateViewport();
    viewportReady.value = true;
    window.addEventListener("resize", updateViewport);
});

onUnmounted(() => {
    window.removeEventListener("resize", updateViewport);
});
</script>

<template>
  <div class="flex h-full flex-col">
    <div v-if="viewportReady && !showDesktopPortfolio" class="relative z-50 shrink-0 px-4 pt-2 lg:hidden">
      <div class="flex items-center gap-2">
        <button
          type="button"
          class="hover-surface flex size-10 items-center justify-center rounded-md text-muted-foreground transition-colors md:hidden"
          :aria-label="t('chat.history')"
          :title="t('chat.history')"
          @click="openMobileHistory"
        >
          <PanelLeftOpen class="size-4" />
        </button>
        <PortfolioSummaryTrigger
          class="min-w-0 flex-1"
          :expanded="mobilePortfolioOpen"
          @toggle="toggleMobilePortfolio"
        />
      </div>
      <Transition name="mobile-portfolio-panel">
        <section
          v-if="mobilePortfolioOpen"
          id="mobile-portfolio-panel"
          class="mobile-portfolio-panel absolute inset-x-0 top-full max-h-[min(72dvh,48rem)] overscroll-contain overflow-y-auto border-b border-border/50 bg-background"
          role="region"
          :aria-label="t('nav.portfolio')"
        >
          <PortfolioSidebar embedded />
        </section>
      </Transition>
    </div>
    <div class="flex min-h-0 flex-1">
      <div
        v-if="showDesktopHistory"
        class="flex shrink-0 flex-col overflow-hidden border-r border-border/40 bg-card/30 transition-[width] duration-300 ease-in-out"
        :style="{ width: showSidebarHistory ? '16rem' : '2.5rem' }"
      >
        <div v-if="showSidebarHistory" class="shrink-0 px-2 pt-3">
          <SidebarModeSwitch />
        </div>
        <ConversationList
          :ref="bindHistoryRef"
          class="min-h-0 flex-1"
          :collapsed="!showSidebarHistory"
          :active-id="chat.conversationId"
          :generating-ids="chat.generatingIds"
          @select="panel.selectConversation"
          @new-chat="panel.newChat"
          @toggle="showSidebarHistory = !showSidebarHistory"
          @deleted="panel.onConversationDeleted"
        />
      </div>

      <ChatPanel mode="main" />

      <PortfolioSidebar v-if="showDesktopPortfolio" />
    </div>
  </div>

  <Teleport to="body">
    <Transition name="overlay">
      <div
        v-if="mobileHistoryOpen"
        class="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm"
        @click="closeMobileHistory"
      />
    </Transition>
    <Transition name="mobile-history-drawer">
      <aside
        v-if="mobileHistoryOpen"
        class="fixed inset-y-0 left-0 z-50 flex w-[min(92vw,24rem)] flex-col bg-background md:hidden"
      >
        <ConversationList
          :ref="bindHistoryRef"
          class="h-full"
          :active-id="chat.conversationId"
          :generating-ids="chat.generatingIds"
          @select="selectMobileConversation"
          @new-chat="startMobileChat"
          @toggle="mobileHistoryOpen = false"
          @deleted="panel.onConversationDeleted"
        />
      </aside>
    </Transition>
  </Teleport>
</template>

<style scoped>
.mobile-history-drawer-enter-active,
.mobile-history-drawer-leave-active,
.mobile-portfolio-panel-enter-active,
.mobile-portfolio-panel-leave-active {
  transition:
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1),
    transform 0.25s cubic-bezier(0.4, 0, 0.2, 1);
}

.mobile-history-drawer-enter-from,
.mobile-history-drawer-leave-to {
  opacity: 0;
  transform: translateX(-16px);
}

.mobile-portfolio-panel-enter-from,
.mobile-portfolio-panel-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

.mobile-portfolio-panel {
  -ms-overflow-style: none;
  scrollbar-width: none;
}

.mobile-portfolio-panel::-webkit-scrollbar {
  display: none;
}
</style>
