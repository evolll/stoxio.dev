<script setup lang="ts">
// Agent-first chat view — the primary interface.
// Left: collapsible conversation history sidebar. Center: chat with inline component cards.
// Right: portfolio context with navigation to detail pages.
import {computed, nextTick, onMounted, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import {advisorApi} from '@/lib/services'
import type {ToolEvent} from '@/lib/services/advisor.service'
import {useChatStore} from '@/stores/chat'
import type {ChatMessageView, ConversationView} from '@/lib/types'
import ConversationList from '@/components/chat/ConversationList.vue'
import EmptyState from '@/components/chat/EmptyState.vue'
import ChatMessageBubble from '@/components/chat/ChatMessageBubble.vue'
import DirectiveRenderer from '@/components/chat/DirectiveRenderer.vue'
import ThinkingBlock from '@/components/chat/ThinkingBlock.vue'
import ToolCallChip from '@/components/chat/ToolCallChip.vue'
import PortfolioSidebar from '@/components/chat/PortfolioSidebar.vue'
import {ChevronRight, MessageSquare, Pencil, Square} from 'lucide-vue-next'

interface TextMessage {
  type: 'text'
  role: 'user' | 'assistant'
  text: string
  context?: string
}

interface ThinkingMessage {
  type: 'thinking'
  text: string
}

interface ToolMessage {
  type: 'tool'
  name: string
  phase: 'start' | 'end'
  args?: string
  resultPreview?: string
}

type Message = TextMessage | ThinkingMessage | ToolMessage

const router = useRouter()
const { t } = useI18n()
const chat = useChatStore()

const messages = ref<Message[]>([])
const input = ref('')
const scrollEl = ref<HTMLElement | null>(null)
const showHistory = ref(false)
const userScrolledUp = ref(false)
const historyRef = ref<InstanceType<typeof ConversationList> | null>(null)
let abortController: AbortController | null = null

const hasMessages = computed(() => messages.value.length > 0)
const lastConversation = computed<ConversationView | null>(
  () => historyRef.value?.lastConversation ?? null,
)

async function scrollToBottom(force = false) {
  if (!force && userScrolledUp.value) {
      return
  }
  await nextTick()
  if (scrollEl.value) {
      scrollEl.value.scrollTop = scrollEl.value.scrollHeight
  }
}

function onScroll() {
  const el = scrollEl.value
  if (!el) {
      return
  }
  const atBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 80
  userScrolledUp.value = !atBottom
}

function newChat() {
  messages.value = []
  chat.conversationId = undefined
  input.value = ''
}

async function selectConversation(id: string) {
  try {
    const history: ChatMessageView[] = await advisorApi.messages(id)
    messages.value = history.flatMap((m) => mapHistoryMessage(m))
    chat.conversationId = id
    userScrolledUp.value = false
    await scrollToBottom(true)
  } catch {
    // ignore load errors
  }
}

function mapHistoryMessage(m: ChatMessageView): Message[] {
  const result: Message[] = []
  const blocks = m.content.blocks
  let i = 0
  while (i < blocks.length) {
    const block = blocks[i]
    switch (block.type) {
      case 'thinking':
        if (block.text) {
            result.push({ type: 'thinking', text: block.text })
        }
        break
      case 'tool_call': {
        const next = blocks[i + 1]
        const preview = next?.type === 'tool_result' ? next.toolResult : undefined
        result.push({
          type: 'tool',
          name: block.toolName ?? '',
          phase: 'end',
          args: block.toolArgs,
          resultPreview: preview,
        })
        if (next?.type === 'tool_result') {
            i++
        }
        break
      }
      case 'tool_result':
        break
      case 'text':
        if (block.text) {
            result.push({ type: 'text', role: m.role as 'user' | 'assistant', text: block.text })
        }
        break
    }
    i++
  }
  return result
}

async function continueLast() {
  const last = lastConversation.value
  if (last) {
    await selectConversation(last.id)
  }
}

function stopGeneration() {
  if (abortController) {
    abortController.abort()
    abortController = null
  }
  chat.sending = false
}

function editMessage(index: number) {
  const msg = messages.value[index]
  if (msg.type !== 'text' || msg.role !== 'user') {
      return
  }
  input.value = msg.text
  messages.value = messages.value.slice(0, index)
}

async function send(question?: string, context?: string) {
  const q = question?.trim() || input.value.trim()
  if (!q || chat.sending) {
      return
  }
  input.value = ''
  userScrolledUp.value = false
  messages.value.push({ type: 'text', role: 'user', text: q, context: context || undefined })
  await scrollToBottom(true)

  chat.sending = true
  abortController = new AbortController()

  await advisorApi.chatStream(q, chat.conversationId, {
    onToken(chunk) {
      const last = messages.value[messages.value.length - 1]
      if (last && last.type === 'text' && last.role === 'assistant') {
        last.text += chunk
      } else {
        messages.value.push({ type: 'text', role: 'assistant', text: chunk })
      }
      scrollToBottom()
    },
    onThinking(chunk) {
      const prev = messages.value[messages.value.length - 1]
      if (prev && prev.type === 'thinking') {
        prev.text += chunk
      } else {
        messages.value.push({ type: 'thinking', text: chunk })
      }
      scrollToBottom()
    },
    onToolEvent(event: ToolEvent) {
      if (event.phase === 'start') {
        messages.value.push({ type: 'tool', name: event.name, phase: 'start', args: event.args })
      } else {
        const toolMsg = [...messages.value].reverse().find(
          (m) => m.type === 'tool' && m.name === event.name && m.phase === 'start',
        )
        if (toolMsg && toolMsg.type === 'tool') {
          toolMsg.phase = 'end'
          toolMsg.resultPreview = event.resultPreview
        }
      }
      scrollToBottom()
    },
    onConversationId(id) {
      chat.conversationId = id
      historyRef.value?.load()
    },
    onError(error) {
      const last = messages.value[messages.value.length - 1]
      if (last && last.type === 'text' && last.role === 'assistant') {
        if (!last.text) {
            last.text = error || t('chat.unavailable')
        }
      } else {
        messages.value.push({ type: 'text', role: 'assistant', text: error || t('chat.unavailable') })
      }
    },
    onDone() {
      chat.sending = false
      abortController = null
    },
  }, abortController.signal, context)
}

function openSymbol(symbol: string) {
  router.push({ name: 'instrument', params: { instrumentId: symbol } })
}

function openPortfolio() {
  router.push({ name: 'portfolio' })
}

// Consume questions from the global ask bar (App.vue) via the chat store
watch(() => chat.pendingQuestion, (q) => {
  if (q) {
    const pending = chat.consumePending()
    if (pending) {
        send(pending.question, pending.context ?? undefined)
    }
  }
})

onMounted(async () => {
  const pending = chat.consumePending()
  if (pending) {
    send(pending.question, pending.context ?? undefined)
  }
})
</script>

<template>
  <div class="flex h-full flex-col">

    <!-- Main: three-column (history | chat | portfolio) -->
    <div class="flex min-h-0 flex-1">
      <!-- Left: Conversation history (hidden on mobile, collapsed by default) -->
      <ConversationList
        ref="historyRef"
        class="hidden md:flex"
        :collapsed="!showHistory"
        :active-id="chat.conversationId"
        @select="selectConversation"
        @new-chat="newChat"
        @toggle="showHistory = !showHistory"
      />

      <!-- Center: Agent conversation -->
      <div ref="scrollEl" class="flex min-w-0 flex-1 flex-col overflow-y-auto px-6 py-4 md:px-12 lg:px-16" @scroll="onScroll">
        <div class="flex w-full flex-1 flex-col">
          <EmptyState v-if="!hasMessages" @select="input = $event; send()">
            <!-- Continue last conversation prompt -->
            <button
              v-if="lastConversation"
              class="mx-auto mt-6 mb-24 flex w-full max-w-md items-center gap-3 rounded-xl border border-border bg-card p-4 text-left transition-colors hover:border-primary/30 hover:bg-muted"
              @click="continueLast()"
            >
              <div class="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10">
                <MessageSquare class="size-4 text-primary" />
              </div>
              <div class="min-w-0 flex-1">
                <p class="truncate text-base font-medium text-foreground">
                  {{ lastConversation.title || t('chat.untitled') }}
                </p>
                <p class="mt-0.5 text-xs text-muted-foreground">{{ t('chat.continueConversation') }}</p>
              </div>
              <ChevronRight class="size-4 shrink-0 text-muted-foreground" />
            </button>
          </EmptyState>

          <div v-else class="space-y-4">
            <template v-for="(m, i) in messages" :key="i">
              <!-- User message with edit button -->
              <div v-if="m.type === 'text' && m.role === 'user'" class="group relative">
                <div v-if="m.context" class="mb-1 flex justify-end">
                  <span class="rounded-md bg-primary/10 px-2 py-0.5 text-[10px] font-medium text-primary">
                    {{ m.context }}
                  </span>
                </div>
                <ChatMessageBubble :role="m.role" :text="m.text" />
                <button
                  v-if="!chat.sending"
                  class="absolute -left-2 top-1/2 -translate-y-1/2 rounded-md p-1 text-muted-foreground opacity-0 transition-opacity hover:bg-muted hover:text-foreground group-hover:opacity-100"
                  @click="editMessage(i)"
                >
                  <Pencil class="size-3" />
                </button>
              </div>
              <!-- Assistant message: prose with inline directive widgets -->
              <DirectiveRenderer
                v-else-if="m.type === 'text' && m.role === 'assistant'"
                :text="m.text"
                @open="openSymbol"
                @open-portfolio="openPortfolio"
              />

              <!-- Thinking block -->
              <ThinkingBlock v-else-if="m.type === 'thinking'" :text="m.text" />

              <!-- Tool call chip -->
              <ToolCallChip
                v-else-if="m.type === 'tool'"
                :name="m.name"
                :phase="m.phase"
                :args="m.args"
                :result-preview="m.resultPreview"
              />
            </template>
            <!-- Stop generation button -->
            <div v-if="chat.sending" class="flex justify-center">
              <button
                class="flex items-center gap-1.5 rounded-full border border-border px-3 py-1.5 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                @click="stopGeneration"
              >
                <Square class="size-3" />
                {{ t('chat.stop') }}
              </button>
            </div>
            <!-- Spacer to keep last message above the floating input bar -->
            <div class="h-24" />
          </div>
        </div>
      </div>

      <!-- Right: Portfolio context -->
      <PortfolioSidebar @open-symbol="openSymbol" />
    </div>
  </div>
</template>
