<script setup lang="ts">
import {shallowRef} from 'vue'
import type {ComponentPublicInstance} from 'vue'
import {useChatStore} from '@/stores/chat'
import {useChatPanel} from '@/composables/useChatPanel'
import ConversationList from '@/components/chat/ConversationList.vue'
import SidebarModeSwitch from '@/components/chat/SidebarModeSwitch.vue'
import ChatPanel from '@/components/chat/ChatPanel.vue'
import PortfolioSidebar from '@/components/chat/PortfolioSidebar.vue'

defineOptions({ name: 'AgentChatView' })

const chat = useChatStore()
const panel = useChatPanel({ lifecycle: false })
const showSidebarHistory = shallowRef(false)

function bindHistoryRef(instance: Element | ComponentPublicInstance | null) {
  panel.historyRef.value = instance as InstanceType<typeof ConversationList> | null
}
</script>

<template>
  <div class="flex h-full flex-col">
    <div class="flex min-h-0 flex-1">
      <div
        class="hidden shrink-0 flex-col overflow-hidden border-r border-border/40 bg-card/30 transition-[width] duration-300 ease-in-out md:flex"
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

      <PortfolioSidebar />
    </div>
  </div>
</template>
