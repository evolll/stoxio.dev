import {defineStore} from 'pinia'
import {ref, watch} from 'vue'
import {userEventStream} from '@/lib/services/events.service'
import {advisorApi} from '@/lib/services'
import type {ModelTier} from '@/lib/types'

const CHANNEL_NAME = 'stoxio_chat_sync'
// Survives a full-page refresh AND is shared across tabs so any tab (including one opened fresh in a
// new browser tab) can reconnect to a generation that is still running. Deliberately localStorage
// (not sessionStorage): sessionStorage is scoped to a single tab, so a new tab could never see a
// stream started elsewhere. It means "this tab's own stream is in progress for this id", which is
// different from conversationId (intentionally not persisted, to avoid silently continuing an old chat).
const ACTIVE_STREAM_KEY = 'stoxio_active_stream'
const TIER_ORDER: Record<string, number> = {
  FREE: 0,
  STANDARD: 1,
  PRO: 2,
}

/**
 * Global chat store. Entering the chat view always starts a fresh conversation, so the
 * conversationId is deliberately NOT persisted across reloads (a restored id would silently continue
 * an old conversation on a page that looks empty). Resuming a past conversation is done explicitly
 * from the server-driven history list. The sending state is synced across tabs via BroadcastChannel
 * so concurrent tabs never double-send.
 */
export const useChatStore = defineStore('chat', () => {
  const conversationId = ref<string | undefined>(undefined)
  const sending = ref(false)
  // The set of conversations currently generating an answer, for this user, across all tabs and
  // devices. The backend is the source of truth: it is pushed over the user event stream (see
  // bindGeneratingStatus). Drives the sidebar "generating" spinner and the resume decision.
  const generatingIds = ref<Set<string>>(new Set())
  // Context usage of the conversation on screen: the latest turn's input tokens, and the model's
  // context window (fetched once). null tokens means "nothing to show yet".
  const contextTokens = ref<number | null>(null)
  const tiers = ref<ModelTier[]>([])
  const tier = ref<string>('FREE')

  // -- Transient --
  const pendingQuestion = ref<string | null>(null)
  const pendingContext = ref<string | null>(null)

  // The active generation's abort callback, registered by whichever view is
  // streaming. Lets the global Ask bar (App.vue) stop generation without
  // owning the AbortController itself. Not a ref: it is an imperative hook, not
  // reactive state.
  let stopHandler: (() => void) | null = null

  // -- Cross-tab sync via BroadcastChannel --
  // Only `sending` is synced: it prevents double-send across tabs. conversationId is intentionally
  // NOT synced, so a fresh chat in one tab never clobbers another tab's active conversation. The
  // generating set is NOT synced here: it comes from the backend over the user event stream, which
  // already covers every tab and device.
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
    }
  }

  function broadcast(type: string, value: unknown) {
    channel?.postMessage({ type, value })
  }

  watch(sending, (val) => broadcast('sending', val))

  // -- Generating status (server-driven, cross-device) --
  // Subscribes to the per-user event stream and mirrors the backend's authoritative generating set.
  // Idempotent and safe to call on every chat-view mount; the underlying stream is a shared singleton.
  let unbindGenerating: (() => void) | null = null

  function bindGeneratingStatus() {
    if (!unbindGenerating) {
      unbindGenerating = userEventStream.on('generating', (event) => {
        generatingIds.value = new Set(event.conversationIds)
      })
    }
    // start() is idempotent; calling it on every mount also revives the stream after a prior stop
    // (for example a logout/login cycle in the same page session).
    userEventStream.start()
    // Fetch the tier list once so the selector and context-usage bar have the context windows.
    loadTiers()
  }

  function setTiers(list: ModelTier[] | null | undefined) {
    tiers.value = [...(list ?? [])].sort((a, b) => {
      const aRank = TIER_ORDER[a.tier] ?? Number.MAX_SAFE_INTEGER
      const bRank = TIER_ORDER[b.tier] ?? Number.MAX_SAFE_INTEGER
      if (aRank !== bRank) {
        return aRank - bRank
      }
      return a.tier.localeCompare(b.tier)
    })
    if (tiers.value.length > 0 && !tiers.value.some((item) => item.tier === tier.value)) {
      tier.value = tiers.value[0].tier
    }
  }

  function loadTiers() {
    if (tiers.value.length === 0) {
      advisorApi.models().then(setTiers).catch(() => { /* non-critical */ })
    }
  }

  // Sets the current conversation's context usage to a turn's input tokens (null clears the display).
  function setContextTokens(tokens: number | null | undefined) {
    contextTokens.value = tokens ?? null
  }

  function unbindGeneratingStatus() {
    unbindGenerating?.()
    unbindGenerating = null
    userEventStream.stop()
  }

  // -- Actions --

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

  // The streaming view registers how to abort the current generation; cleared
  // when the turn finishes. The Ask bar calls stop() to trigger it.
  function registerStopHandler(fn: () => void) {
    stopHandler = fn
  }

  function clearStopHandler() {
    stopHandler = null
  }

  function stop() {
    stopHandler?.()
  }

  // -- Active stream tracking (this tab's own stream, for refresh resume) --
  // Marks the id this tab is itself streaming, so a full-page refresh in THIS tab can reconnect.
  // Stored in localStorage (read on load). The sidebar spinner uses the server-driven generatingIds
  // instead; this marker is only about which stream this tab should try to re-attach to. An optimistic
  // local add to generatingIds gives the sidebar instant feedback before the server event arrives.

  function markActiveStream(id: string) {
    generatingIds.value = new Set(generatingIds.value).add(id)
    try {
      localStorage.setItem(ACTIVE_STREAM_KEY, id)
    } catch { /* localStorage unavailable */ }
  }

  function clearActiveStream() {
    try {
      localStorage.removeItem(ACTIVE_STREAM_KEY)
    } catch { /* localStorage unavailable */ }
  }

  // Reads the in-flight stream id WITHOUT clearing it. Clearing is the caller's responsibility once a
  // resume attempt determines no live stream exists (see AgentChatView.resumeActiveStreamIfAny), so a
  // concurrent tab that still needs the id is not robbed of it.
  function peekActiveStream(): string | null {
    try {
      return localStorage.getItem(ACTIVE_STREAM_KEY)
    } catch {
      return null
    }
  }

  // -- Init --
  initChannel()

  return {
    conversationId,
    sending,
    generatingIds,
    contextTokens,
    tiers,
    tier,
    pendingQuestion,
    pendingContext,
    bindGeneratingStatus,
    unbindGeneratingStatus,
    setTiers,
    loadTiers,
    setContextTokens,
    submit,
    consumePending,
    registerStopHandler,
    clearStopHandler,
    stop,
    markActiveStream,
    clearActiveStream,
    peekActiveStream,
  }
})
