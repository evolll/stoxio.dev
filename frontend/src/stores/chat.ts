import {defineStore} from 'pinia'
import {ref, watch} from 'vue'

const STORAGE_KEY = 'stoxio_chat'
const CHANNEL_NAME = 'stoxio_chat_sync'

interface PersistedState {
  conversationId: string | null
}

/**
 * Global chat store. Persists conversationId to localStorage and syncs sending
 * state across tabs via BroadcastChannel so concurrent tabs never double-send.
 */
export const useChatStore = defineStore('chat', () => {
  // ── Persisted state ──
  const conversationId = ref<string | undefined>(undefined)
  const sending = ref(false)

  // ── Transient ──
  const pendingQuestion = ref<string | null>(null)
  const pendingContext = ref<string | null>(null)

  // ── Restore from localStorage ──
  function restore() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY)
      if (raw) {
        const saved: PersistedState = JSON.parse(raw)
        if (saved.conversationId) {
            conversationId.value = saved.conversationId
        }
      }
    } catch { /* ignore corrupt data */ }
  }

  // ── Persist on change ──
  watch(conversationId, (id) => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ conversationId: id ?? null }))
  })

  // ── Cross-tab sync via BroadcastChannel ──
  let channel: BroadcastChannel | null = null

  function initChannel() {
    if (typeof BroadcastChannel === 'undefined') {
        return
    }
    channel = new BroadcastChannel(CHANNEL_NAME)
    channel.onmessage = (e) => {
      const msg = e.data
      if (msg.type === 'sending') {
        sending.value = msg.value
      }
      if (msg.type === 'conversationId') {
        conversationId.value = msg.value ?? undefined
      }
    }
  }

  function broadcast(type: string, value: unknown) {
    channel?.postMessage({ type, value })
  }

  // Sync sending across tabs
  watch(sending, (val) => broadcast('sending', val))
  watch(conversationId, (val) => broadcast('conversationId', val ?? null))

  // ── Actions ──

  function submit(question: string, context?: string) {
    if (sending.value) {
        return
    }
    pendingQuestion.value = question
    pendingContext.value = context ?? null
  }

  function consumePending(): { question: string; context: string | null } | null {
    const q = pendingQuestion.value
    const c = pendingContext.value
    pendingQuestion.value = null
    pendingContext.value = null
    if (!q) {
        return null
    }
    return { question: q, context: c }
  }

  // ── Init ──
  restore()
  initChannel()

  return {
    conversationId,
    sending,
    pendingQuestion,
    pendingContext,
    submit,
    consumePending,
  }
})
