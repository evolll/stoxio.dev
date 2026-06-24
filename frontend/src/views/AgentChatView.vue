<script setup lang="ts">
// Agent-first chat view — the primary interface.
// Left: collapsible conversation history sidebar. Center: chat with inline component cards.
// Right: portfolio context with navigation to detail pages.
//
// Conversation model (frontend, in-session):
//   A conversation is a list of Turns. Each Turn is one user message that may have several
//   *versions* (edits): every version keeps its own user text and its own assistant response, so
//   editing a message branches it (ChatGPT-style ‹1/2›) instead of discarding the old answer. Only
//   the active version of each turn is rendered. The backend conversation memory stays linear — a
//   branch is a client-side record, and a reload keeps only whatever the server stored last.
import {computed, nextTick, onActivated, onMounted, ref, watch, watchEffect} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import {advisorApi} from '@/lib/services'
import type {AskAnswer, AskEvent, AskQuestion, ToolEvent} from '@/lib/services/advisor.service'
import {useChatStore} from '@/stores/chat'
import type {ChatMessageView, ContextUsage, ConversationView} from '@/lib/types'
import ConversationList from '@/components/chat/ConversationList.vue'
import SidebarModeSwitch from '@/components/chat/SidebarModeSwitch.vue'
import EmptyState from '@/components/chat/EmptyState.vue'
import ChatMessageBubble from '@/components/chat/ChatMessageBubble.vue'
import DirectiveRenderer from '@/components/chat/DirectiveRenderer.vue'
import AgentProcessGroup from '@/components/chat/AgentProcessGroup.vue'
import AskForm from '@/components/chat/AskForm.vue'
import PortfolioSidebar from '@/components/chat/PortfolioSidebar.vue'
import {Check, ChevronLeft, ChevronRight, MessageSquare, Pencil, X} from 'lucide-vue-next'

// Named so <KeepAlive :include="['AgentChatView']"> in App.vue caches this view: navigating away and
// back must keep an in-progress streamed answer rendering instead of remounting into a blank chat.
defineOptions({ name: 'AgentChatView' })

interface TextMessage {
  type: 'text'
  role: 'assistant'
  text: string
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

// The advisor paused the turn to ask the user a structured question (askUser tool). Carries the
// question payload; `answers` is set once the user has responded (and on history reload), which the
// AskForm renders read-only. Unlike a ToolMessage it is never folded into the process group.
interface AskMessage {
  type: 'ask'
  askId: string
  questions: AskQuestion[]
  answers?: AskAnswer[]
}

// A response is the ordered stream of assistant output for one turn version.
type ResponseMessage = TextMessage | ThinkingMessage | ToolMessage | AskMessage

// One attempt at a turn: the user's text plus the assistant response it produced. When loaded from
// the server, messageId/parentId carry the conversation-tree identity so edits can branch off the
// right parent and version switches can address the right sibling; they are undefined for a freshly
// sent version that has not yet been reloaded from the server.
interface TurnVersion {
  userText: string
  userContext?: string
  response: ResponseMessage[]
  messageId?: string
  parentId?: string | null
}

// One user message and all its edit versions; `active` selects the visible one.
interface Turn {
  versions: TurnVersion[]
  active: number
}

// A rendered response is prose (one assistant text message), a folded process group (a run of
// adjacent thinking/tool steps), or an ask widget (a question the user must answer, never folded).
// `groupResponse` collapses a flat response into these.
type ResponseSegment =
  | { kind: 'text'; text: string }
  | { kind: 'process'; steps: (ThinkingMessage | ToolMessage)[] }
  | { kind: 'ask'; ask: AskMessage }

const router = useRouter()
const { t } = useI18n()
const chat = useChatStore()

const turns = ref<Turn[]>([])
const input = ref('')
const scrollEl = ref<HTMLElement | null>(null)
const showHistory = ref(false)
const userScrolledUp = ref(false)
const historyRef = ref<InstanceType<typeof ConversationList> | null>(null)
let abortController: AbortController | null = null
// Set while a user-initiated stop is rolling the turn back, so the aborted stream's trailing
// onError/onDone callbacks become no-ops instead of writing an error into the wrong (rolled-back) turn.
let stopping = false

// Index of the turn currently being edited, and its working text. -1 = not editing.
const editingTurn = ref(-1)
const editingText = ref('')
let activeTitleHint: string | null = null

const TITLE_HINT_MAX_LENGTH = 36
const TITLE_REFRESH_DELAYS = [800, 1800, 3500, 6500, 10000, 15000]
const CONTEXT_USAGE_REFRESH_DELAYS = [1200, 3000, 7000]

const hasMessages = computed(() => turns.value.length > 0)

// Cached — never resets to null so the continue-conversation button doesn't flicker
// during sidebar collapse/expand transitions (historyRef briefly unmounts).
const lastConversation = ref<ConversationView | null>(null)
watchEffect(() => {
  const lc = historyRef.value?.lastConversation ?? null
  if (lc) {
    lastConversation.value = lc
  }
})

// The active version of a turn (the one rendered / appended to while streaming).
function activeVersion(turn: Turn): TurnVersion {
  return turn.versions[turn.active]
}

// The response of the turn currently streaming (last turn, active version), or null when idle.
function streamingResponse(): ResponseMessage[] | null {
  const turn = turns.value[turns.value.length - 1]
  return turn ? activeVersion(turn).response : null
}

// Folds a flat response into rendered segments: assistant text stays inline and an ask widget stands
// on its own (it is an action the user must take), while adjacent thinking/tool steps merge into one
// collapsible process group.
function groupResponse(response: ResponseMessage[]): ResponseSegment[] {
  const segments: ResponseSegment[] = []
  let group: (ThinkingMessage | ToolMessage)[] = []
  const flush = () => {
    if (group.length) {
      segments.push({ kind: 'process', steps: group })
      group = []
    }
  }
  for (const msg of response) {
    if (msg.type === 'text') {
      flush()
      segments.push({ kind: 'text', text: msg.text })
    } else if (msg.type === 'ask') {
      flush()
      segments.push({ kind: 'ask', ask: msg })
    } else {
      group.push(msg)
    }
  }
  flush()
  return segments
}

// Whether a turn's active response carries actual assistant prose (not just thinking/tool steps).
// Drives the per-answer disclaimer: a turn with only a process group, or one not yet started,
// shows none.
function responseHasText(turn: Turn): boolean {
  return activeVersion(turn).response.some((m) => m.type === 'text' && m.text.trim().length > 0)
}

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
  turns.value = []
  chat.conversationId = undefined
  chat.setContextTokens(null)
  input.value = ''
  editingTurn.value = -1
}

// When the history list deletes a conversation: if it was the one on screen, reset to a blank chat
// (its transcript is now gone); otherwise the current view is unaffected.
function onConversationDeleted(id: string) {
  if (chat.conversationId === id) {
    newChat()
  }
}

async function selectConversation(id: string) {
  // Re-selecting the conversation already on screen is a no-op — never tear down its live stream.
  if (id === chat.conversationId) {
    return
  }
  // Leaving a conversation that is streaming in THIS tab: detach the local stream but leave the
  // backend generating, so it keeps running and can be resumed later (the sidebar spinner stays).
  if (chat.sending) {
    detachStream()
  }
  try {
    const history: ChatMessageView[] = await advisorApi.messages(id)
    turns.value = mapHistoryToTurns(history)
    chat.conversationId = id
    chat.setContextTokens(null)
    await refreshContextUsage(id)
    userScrolledUp.value = false
    await scrollToBottom(true)
    // If this conversation is still generating (here, another tab, or left running), reconnect to its
    // live stream instead of showing a frozen transcript.
    await attachResumeStream(id)
  } catch {
    // ignore load errors
  }
}

async function refreshContextUsage(conversationId = chat.conversationId) {
  if (!conversationId) {
    chat.setContextTokens(null)
    return
  }
  try {
    const usage = await advisorApi.contextUsage(conversationId, chat.tier)
    if (chat.conversationId === conversationId) {
      chat.setContextTokens(usage.tokens ?? null)
    }
  } catch {
    // keep the last known value
  }
}

function scheduleContextUsageRefresh(conversationId: string) {
  for (const delay of CONTEXT_USAGE_REFRESH_DELAYS) {
    window.setTimeout(() => {
      if (chat.conversationId === conversationId) {
        refreshContextUsage(conversationId)
      }
    }, delay)
  }
}

// Detaches this tab from the live stream WITHOUT cancelling the backend generation: aborts the local
// fetch and clears the streaming state, but does not call the stop endpoint and does not roll back the
// turn. Used when navigating away to another conversation while one is still generating.
function detachStream() {
  stopping = true
  if (abortController) {
    abortController.abort()
    abortController = null
  }
  chat.sending = false
  chat.clearStopHandler()
}

// Rebuilds the multi-version turns from the stored conversation tree. User messages sharing a parent
// are the edit versions of one turn; the active path (onActivePath rows) orders the turns top-to-bottom
// and selects which version each turn shows. Each version's response is the blocks of its own
// assistant answer, so switching ‹n/total› reveals that version's answer.
function mapHistoryToTurns(history: ChatMessageView[]): Turn[] {
  // Group the edit versions of each turn by parent (sibling user messages), oldest first. The root
  // group (parentId === null) uses a sentinel key.
  const ROOT_KEY = '__root__'
  const groupKey = (m: ChatMessageView) => m.parentId ?? ROOT_KEY
  const groups = new Map<string, ChatMessageView[]>()
  for (const m of history) {
    if (m.role !== 'user') {
      continue
    }
    const key = groupKey(m)
    const list = groups.get(key) ?? []
    list.push(m)
    groups.set(key, list)
  }
  for (const list of groups.values()) {
    list.sort((a, b) => a.createdAt.localeCompare(b.createdAt))
  }

  // The active assistant answer of a user message (single ACTIVE child), then the next user message
  // it leads to on the active path.
  const activeAssistantOf = (userMsg: ChatMessageView) =>
    history.find((m) => m.role === 'assistant' && m.parentId === userMsg.id && m.onActivePath)
  const nextActiveUser = (assistant: ChatMessageView) =>
    history.find((m) => m.role === 'user' && m.parentId === assistant.id && m.onActivePath)

  // Build one turn from a user message's whole sibling group, with `active` pointing at the on-path
  // version (the one the walk arrived through).
  const turnFor = (activeUser: ChatMessageView): Turn => {
    const group = groups.get(groupKey(activeUser)) ?? [activeUser]
    const versions: TurnVersion[] = group.map((u) => {
      // A version's response is its own assistant answer (any ACTIVE child; on-path for the active
      // version, the lone child for the others).
      const assistant = history.find((m) => m.role === 'assistant' && m.parentId === u.id)
      return {
        userText: userTextOf(u),
        response: assistant ? mapAssistantBlocks(assistant) : [],
        messageId: u.id,
        parentId: u.parentId,
      }
    })
    const active = Math.max(0, group.findIndex((u) => u.id === activeUser.id))
    return { versions, active }
  }

  // Walk the active path from its root user message, emitting one turn per branch group.
  const result: Turn[] = []
  let current: ChatMessageView | undefined =
    history.find((m) => m.role === 'user' && m.parentId == null && m.onActivePath)
  const visited = new Set<string>()
  while (current && !visited.has(current.id)) {
    visited.add(current.id)
    result.push(turnFor(current))
    const assistant = activeAssistantOf(current)
    current = assistant ? nextActiveUser(assistant) : undefined
  }
  return result
}

function userTextOf(m: ChatMessageView): string {
  return m.content.blocks
    .filter((b) => b.type === 'text' && b.text)
    .map((b) => b.text)
    .join('')
}

function mapAssistantBlocks(m: ChatMessageView): ResponseMessage[] {
  const result: ResponseMessage[] = []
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
        // askUser is the pause-for-input tool: render it as the ask widget, not a folded tool chip.
        // Its args carry the question payload we stored (askId/questions).
        if (block.toolName === 'askUser') {
          const ask = parseAskMessage(block.toolArgs, next?.type === 'tool_result' ? next.toolResult : undefined)
          if (ask) {
            result.push(ask)
            if (next?.type === 'tool_result') {
              i++
            }
            break
          }
        }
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
            result.push({ type: 'text', role: 'assistant', text: block.text })
        }
        break
    }
    i++
  }
  return result
}

// Parses an askUser tool_call's stored args into an AskMessage; null if the JSON is malformed.
function parseAskMessage(args: string | undefined, result: string | undefined): AskMessage | null {
  if (!args) {
    return null
  }
  try {
    const parsed = JSON.parse(args)
    if (!parsed || !Array.isArray(parsed.questions)) {
      return null
    }
    return {
      type: 'ask',
      askId: typeof parsed.askId === 'string' ? parsed.askId : '',
      questions: parseQuestions(parsed.questions),
      answers: parseAnswers(result),
    }
  } catch {
    return null
  }
}

function parseQuestions(rawQuestions: unknown[]): AskQuestion[] {
  return rawQuestions
    .filter((question) => question && typeof (question as { question?: unknown }).question === 'string')
    .map((question, index) => {
      const q = question as AskQuestion
      return {
        id: typeof q.id === 'string' && q.id.length > 0 ? q.id : `question-${index + 1}`,
        question: q.question,
        inputType: q.inputType ?? 'SINGLE',
        options: Array.isArray(q.options) ? q.options : [],
        allowCustom: q.allowCustom === true,
        placeholder: q.placeholder,
      }
    })
}

function parseAnswers(result: string | undefined): AskAnswer[] | undefined {
  if (!result) {
    return undefined
  }
  try {
    const parsed = JSON.parse(result)
    const answers = Array.isArray(parsed?.answers) ? parsed.answers : []
    return answers
      .filter((answer: unknown) => answer && typeof (answer as { questionId?: unknown }).questionId === 'string')
      .map((answer: AskAnswer) => ({
        questionId: answer.questionId,
        selectedLabels: Array.isArray(answer.selectedLabels) ? answer.selectedLabels : [],
        text: answer.text,
      }))
  } catch {
    return undefined
  }
}

async function continueLast() {
  const last = lastConversation.value
  if (last) {
    await selectConversation(last.id)
  }
}

// True stop (Gemini-style): cancel the backend generation, abort the local stream, then roll the
// turn back — the question returns to the input box and the in-flight turn is removed. The backend
// soft-marks the stopped turn aborted (kept for audit) so it never reappears on reload.
function stopGeneration() {
  // Guard the aborted stream's trailing callbacks before we abort and roll back.
  stopping = true
  // Tell the backend to cancel; it unwinds at its next checkpoint and rolls the turn back server-side.
  const id = chat.conversationId
  if (id) {
    advisorApi.stop(id).catch(() => { /* best-effort; local rollback proceeds regardless */ })
  }
  if (abortController) {
    abortController.abort()
    abortController = null
  }
  chat.sending = false
  chat.clearStopHandler()
  chat.clearActiveStream()
  rollbackLastTurn()
}

// Rolls back the last (just-stopped) turn and restores its question to the input box. Handles the two
// shapes a turn can have: a plain send (single version → remove the whole turn) and an edit branch
// (multiple versions → drop just the empty version that was being generated, falling back to the
// previous version so the earlier answer and the ‹n/total› switcher stay intact).
function rollbackLastTurn() {
  const turn = turns.value[turns.value.length - 1]
  if (!turn) {
    return
  }
  // Restore this attempt's question text so the user can edit and resend it.
  input.value = activeVersion(turn).userText

  if (turn.versions.length > 1) {
    // Edit branch: discard the empty version being generated, return to the prior version.
    turn.versions.pop()
    turn.active = turn.versions.length - 1
  } else {
    // Plain send: the whole turn goes away.
    turns.value.pop()
  }
}

function titleHintFromQuestion(question: string): string {
  const title = question
    .split('\n')
    .map((part) => part.trim())
    .filter(Boolean)
    .join(' ')
  if (title.length <= TITLE_HINT_MAX_LENGTH) {
    return title
  }
  return `${title.slice(0, TITLE_HINT_MAX_LENGTH).trim()}...`
}

function scheduleTitleRefresh(conversationId: string) {
  for (const delay of TITLE_REFRESH_DELAYS) {
    window.setTimeout(() => {
      if (chat.conversationId === conversationId) {
        historyRef.value?.load({ silent: true })
      }
    }, delay)
  }
}

// ── Editing & version switching ──

function startEdit(turnIndex: number) {
  if (chat.sending) {
      return
  }
  editingTurn.value = turnIndex
  editingText.value = activeVersion(turns.value[turnIndex]).userText
}

function cancelEdit() {
  editingTurn.value = -1
  editingText.value = ''
}

// Confirms an edit: branches a new version off the edited message's parent and re-sends. The new
// version is appended locally for immediate feedback, then the turn becomes the last (its old
// downstream lives on as an off-path branch on the server, not destroyed). Once generation finishes
// the tree is reloaded so ids, the ‹n/total› switcher, and the preserved old branch all reconcile.
async function confirmEdit(turnIndex: number) {
  const text = editingText.value.trim()
  if (!text || chat.sending) {
      return
  }
  const turn = turns.value[turnIndex]
  const edited = activeVersion(turn)
  const context = edited.userContext
  // The new version branches off the same parent as the edited version (an edit is a sibling, not a
  // descendant, of what it replaces).
  const parentMessageId = edited.parentId ?? undefined
  cancelEdit()
  // Show the new attempt immediately: drop the now-stale downstream turns locally and add the version.
  // The server keeps the old branch; the post-generation reload restores it as switchable.
  turns.value = turns.value.slice(0, turnIndex + 1)
  turn.versions.push({ userText: text, userContext: context, response: [], parentId: edited.parentId })
  turn.active = turn.versions.length - 1
  await runGeneration(text, context, false, parentMessageId)
  await reloadTree()
}

// Switches to another edit version of a turn. With a persisted branch (the version has a server id),
// this asks the backend to make that version active and rebuilds turns from the returned tree, so the
// switch survives reload and the model's context follows the selected branch. Versions not yet
// persisted (a brand-new local send) fall back to a local-only switch.
async function switchVersion(turnIndex: number, delta: number) {
  const turn = turns.value[turnIndex]
  const next = turn.active + delta
  if (next < 0 || next >= turn.versions.length || chat.sending) {
      return
  }
  const targetId = turn.versions[next].messageId
  const conversationId = chat.conversationId
  if (targetId && conversationId) {
    try {
      const tree = await advisorApi.switchBranch(conversationId, targetId)
      turns.value = mapHistoryToTurns(tree)
      await refreshContextUsage(conversationId)
      return
    } catch {
      // fall through to a local switch if the server call fails
    }
  }
  turn.active = next
}

// Reloads the conversation tree from the server and rebuilds turns, preserving scroll position.
async function reloadTree() {
  const id = chat.conversationId
  if (!id) {
      return
  }
  try {
    const history = await advisorApi.messages(id)
    turns.value = mapHistoryToTurns(history)
    await refreshContextUsage(id)
  } catch {
    // keep the optimistic local state on load failure
  }
}

// ── Sending ──

async function send(question?: string, context?: string) {
  const q = question?.trim() || input.value.trim()
  if (!q || chat.sending) {
      return
  }
  const wasNewConversation = !chat.conversationId
  const titleHint = wasNewConversation ? titleHintFromQuestion(q) : null
  if (titleHint) {
    activeTitleHint = titleHint
  }
  input.value = ''
  turns.value.push({ versions: [{ userText: q, userContext: context || undefined, response: [] }], active: 0 })
  try {
    await runGeneration(q, context, true)
  } finally {
    if (activeTitleHint === titleHint) {
      activeTitleHint = null
    }
  }
  // Reload so the freshly sent turn (and its answer) pick up their server ids, enabling later edits
  // and version switches on this turn.
  await reloadTree()
  // A new conversation's title is generated asynchronously server-side from this first exchange;
  // refresh the history list shortly after so the generated title appears without a manual reload.
  if (wasNewConversation && chat.conversationId) {
    if (titleHint) {
      historyRef.value?.applyTitleHint(chat.conversationId, titleHint)
    }
    scheduleTitleRefresh(chat.conversationId)
  }
}

// The streaming callbacks that append model output into the active (last) turn's response. Shared by
// a freshly sent generation and a reconnected (resumed) one, since both speak the same event stream.
function streamCallbacks() {
  return {
    onToken(chunk: string) {
      const response = streamingResponse()
      if (!response) {
          return
      }
      const last = response[response.length - 1]
      if (last && last.type === 'text') {
        last.text += chunk
      } else {
        response.push({ type: 'text', role: 'assistant', text: chunk })
      }
      scrollToBottom()
    },
    onThinking(chunk: string) {
      const response = streamingResponse()
      if (!response) {
          return
      }
      const prev = response[response.length - 1]
      if (prev && prev.type === 'thinking') {
        prev.text += chunk
      } else {
        response.push({ type: 'thinking', text: chunk })
      }
      scrollToBottom()
    },
    onToolEvent(event: ToolEvent) {
      const response = streamingResponse()
      if (!response) {
          return
      }
      if (event.phase === 'start') {
        response.push({ type: 'tool', name: event.name, phase: 'start', args: event.args })
      } else {
        const toolMsg = [...response].reverse().find(
          (m) => m.type === 'tool' && m.name === event.name && m.phase === 'start',
        )
        if (toolMsg && toolMsg.type === 'tool') {
          toolMsg.phase = 'end'
          toolMsg.resultPreview = event.resultPreview
        }
      }
      scrollToBottom()
    },
    onConversationId(id: string) {
      chat.conversationId = id
      // Remember the in-flight stream so a full-page refresh can reconnect to it.
      chat.markActiveStream(id)
      if (activeTitleHint) {
        historyRef.value?.applyTitleHint(id, activeTitleHint)
      }
      historyRef.value?.load({ silent: true })
    },
    onContextUsage(usage: ContextUsage) {
      chat.setContextTokens(usage.tokens ?? null)
    },
    onAsk(event: AskEvent) {
      const response = streamingResponse()
      if (!response) {
          return
      }
      response.push({
        type: 'ask',
        askId: event.askId,
        questions: event.questions,
      })
      scrollToBottom()
    },
    onError(error: string) {
      if (stopping) {
          return
      }
      const response = streamingResponse()
      if (!response) {
          return
      }
      const last = response[response.length - 1]
      if (last && last.type === 'text') {
        if (!last.text) {
            last.text = error || t('chat.unavailable')
        }
      } else {
        response.push({ type: 'text', role: 'assistant', text: error || t('chat.unavailable') })
      }
    },
    onDone() {
      if (stopping) {
          return
      }
      chat.sending = false
      abortController = null
      chat.clearStopHandler()
      chat.clearActiveStream()
      if (chat.conversationId) {
        scheduleContextUsageRefresh(chat.conversationId)
      }
    },
  }
}

// Streams one generation into the active version of the last turn. `scrollFirst` forces a scroll to
// the freshly added user message before tokens arrive. `parentMessageId` is set for an edit (the new
// version branches off that parent); omitted for a normal send, which extends the active path.
async function runGeneration(q: string, context: string | undefined, scrollFirst: boolean, parentMessageId?: string) {
  stopping = false
  userScrolledUp.value = false
  if (scrollFirst) {
    await scrollToBottom(true)
  }

  chat.sending = true
  abortController = new AbortController()
  // Let the global Ask bar's stop button abort this generation.
  chat.registerStopHandler(stopGeneration)

  await advisorApi.chatStream(q, chat.conversationId, streamCallbacks(), abortController.signal, context, parentMessageId, chat.tier)
}

// Answers an askUser question batch and streams the resumed assistant turn. The answers become the
// askUser tool result, so no extra user turn is inserted into the transcript.
async function submitAnswer(ask: AskMessage, answers: AskAnswer[]) {
  const conversationId = chat.conversationId
  if (!conversationId || chat.sending || answers.length === 0) {
    return
  }
  ask.answers = answers
  stopping = false
  userScrolledUp.value = false
  await scrollToBottom(true)
  chat.sending = true
  abortController = new AbortController()
  chat.registerStopHandler(stopGeneration)
  await advisorApi.answer(conversationId, answers, ask.askId, streamCallbacks(), abortController.signal)
  // Reload so the answered tool_result and continuation are reconciled from the server.
  await reloadTree()
}

// On first mount after a full-page refresh, or when a new tab opens the app, reconnect to a
// generation that is still running. The in-flight stream id is shared via localStorage (so a fresh
// tab sees it too). The transcript is loaded from history; attachResumeStream then replays the answer
// so far and continues live, or falls back to the persisted transcript if nothing is live.
async function resumeActiveStreamIfAny() {
  const id = chat.peekActiveStream()
  if (!id) {
    return
  }
  try {
    const history: ChatMessageView[] = await advisorApi.messages(id)
    turns.value = mapHistoryToTurns(history)
    chat.conversationId = id
    chat.setContextTokens(null)
    await refreshContextUsage(id)
  } catch {
    // Owned-elsewhere or gone: drop the marker so we don't keep retrying a dead id.
    chat.clearActiveStream()
    return
  }
  await attachResumeStream(id)
}

// Reconnects to a possibly-live generation for [id], assuming its transcript is already loaded into
// `turns`. Only conversations marked as generating (this id == the shared active-stream id) are
// reconnected; others just show their persisted transcript. Shared by the refresh/new-tab path
// (resumeActiveStreamIfAny) and the history-list path (selectConversation).
async function attachResumeStream(id: string) {
  // Not the generating conversation: nothing to resume, and must NOT touch the active-stream marker
  // (another conversation, possibly in another tab, may own it).
  if (!chat.generatingIds.has(id)) {
    await scrollToBottom(true)
    return
  }
  // Let the server decide whether a live stream still exists. An askUser answer is persisted as a
  // tool_result before the continuation finishes, so the last response may be non-empty while the
  // resumed generation is still active.
  const lastTurn = turns.value[turns.value.length - 1]
  if (!lastTurn) {
    // No turn to resume into.
    chat.clearActiveStream()
    await scrollToBottom(true)
    return
  }

  chat.sending = true
  abortController = new AbortController()
  chat.registerStopHandler(stopGeneration)
  chat.markActiveStream(id)
  stopping = false
  await scrollToBottom(true)

  const result = await advisorApi.resumeStream(id, streamCallbacks(), abortController.signal)
  if (result !== 'streaming') {
    // Nothing live to reconnect to: drop the streaming state and show the persisted transcript by
    // reloading history (the turn finished server-side between load and reconnect).
    chat.sending = false
    abortController = null
    chat.clearStopHandler()
    chat.clearActiveStream()
    if (result === 'no-active-stream') {
      try {
        turns.value = mapHistoryToTurns(await advisorApi.messages(id))
        await scrollToBottom(true)
      } catch { /* ignore */ }
    }
  }
}

function openSymbol(symbol: string) {
  router.push({ name: 'instrument', params: { instrumentId: symbol } })
}

function openPortfolio() {
  router.push({ name: 'portfolio' })
}

// A timeline item's optional link. External URLs open in a new tab; anything else is treated as an
// in-app instrument id (the common case the model produces) and routed to its detail page.
function openLink(link: string) {
  if (/^https?:\/\//i.test(link)) {
    window.open(link, '_blank', 'noopener,noreferrer')
  } else {
    openSymbol(link)
  }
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

watch(() => chat.tier, () => {
  refreshContextUsage()
})

// Consumes a question queued by the global Ask bar, if any. Returns true if one was sent.
function consumeAndSend(): boolean {
  const pending = chat.consumePending()
  if (pending) {
    send(pending.question, pending.context ?? undefined)
    return true
  }
  return false
}

onMounted(async () => {
  // First mount of the cached view. Subscribe to the server-driven generating status so the sidebar
  // spinner reflects every tab and device. A pending question from the Ask bar starts a fresh chat; an
  // in-progress generation left running before a full-page refresh is reattached. Otherwise the view
  // stays empty (EmptyState), since resuming a past conversation is explicit via the history list.
  chat.bindGeneratingStatus()
  if (consumeAndSend()) {
    return
  }
  await resumeActiveStreamIfAny()
})

// KeepAlive re-entry (navigated back to the chat). The component instance, and any in-flight stream,
// is preserved, so we must NOT clear here. We only pick up a question queued from another page.
onActivated(() => {
  consumeAndSend()
})
</script>

<template>
  <div class="flex h-full flex-col">

    <!-- Main: three-column (history | chat | portfolio) -->
    <div class="flex min-h-0 flex-1">
      <!-- Left: mode switch (Chat | Tasks) + conversation history (hidden on mobile).
           Stable outer container with a smooth width transition — a single ConversationList
           instance handles its own collapsed/expanded fade internally, so the center column
           never jumps during sidebar toggle. -->
      <div
        class="hidden shrink-0 flex-col overflow-hidden border-r border-border/40 bg-card/30 transition-[width] duration-300 ease-in-out md:flex"
        :style="{ width: showHistory ? '16rem' : '2.5rem' }"
      >
        <div v-if="showHistory" class="shrink-0 px-2 pt-3">
          <SidebarModeSwitch />
        </div>
        <ConversationList
          ref="historyRef"
          class="min-h-0 flex-1"
          :collapsed="!showHistory"
          :active-id="chat.conversationId"
          :generating-ids="chat.generatingIds"
          @select="selectConversation"
          @new-chat="newChat"
          @toggle="showHistory = !showHistory"
          @deleted="onConversationDeleted"
        />
      </div>

      <!-- Center: Agent conversation -->
      <div ref="scrollEl" class="flex min-w-0 flex-1 flex-col overflow-y-auto px-6 py-4 md:px-12 lg:px-16" @scroll="onScroll">
        <div class="flex w-full flex-1 flex-col">
          <Transition name="content-fade" mode="out-in">
            <EmptyState v-if="!hasMessages" key="empty" @select="input = $event; send()">
              <!-- Continue last conversation prompt -->
              <button
                v-if="lastConversation"
                class="mx-auto mt-6 mb-24 flex w-full max-w-md items-center gap-3 rounded-xl border border-border bg-card p-4 text-left transition-colors hover:border-primary/30"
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

            <div v-else key="messages" class="space-y-4">
            <template v-for="(turn, ti) in turns" :key="ti">
              <!-- User message: bubble, edit control, and version switcher -->
              <div class="group relative">
                <!-- Inline editor -->
                <div v-if="editingTurn === ti" class="flex flex-col items-end gap-2">
                  <textarea
                    v-model="editingText"
                    rows="3"
                    class="w-full max-w-[75%] resize-none rounded-2xl border border-primary/30 bg-background px-4 py-2.5 text-base leading-relaxed text-foreground outline-none focus:ring-1 focus:ring-primary/20"
                    @keydown.esc="cancelEdit"
                  />
                  <div class="flex items-center gap-2">
                    <button
                      class="hover-surface flex items-center gap-1 rounded-full border border-border px-3 py-1 text-xs font-medium text-muted-foreground transition-colors"
                      @click="cancelEdit"
                    >
                      <X class="size-3" />
                      {{ t('common.cancel') }}
                    </button>
                    <button
                      class="flex items-center gap-1 rounded-full bg-primary px-3 py-1 text-xs font-medium text-primary-foreground transition-opacity hover:opacity-90 disabled:opacity-40"
                      :disabled="!editingText.trim()"
                      @click="confirmEdit(ti)"
                    >
                      <Check class="size-3" />
                      {{ t('chat.saveAndResend') }}
                    </button>
                  </div>
                </div>
                <!-- Rendered user message -->
                <template v-else>
                  <div v-if="activeVersion(turn).userContext" class="mb-1 flex justify-end">
                    <span class="rounded-md bg-primary/10 px-2 py-0.5 text-[10px] font-medium text-primary">
                      {{ activeVersion(turn).userContext }}
                    </span>
                  </div>
                  <ChatMessageBubble role="user" :text="activeVersion(turn).userText" />
                  <!-- Controls under the bubble: version switcher (when branched) + edit -->
                  <div class="mt-1 flex items-center justify-end gap-2">
                    <div
                      v-if="turn.versions.length > 1"
                      class="flex items-center gap-1 text-[11px] text-muted-foreground"
                    >
                      <button
                        class="hover-surface rounded p-0.5 disabled:opacity-30"
                        :disabled="turn.active === 0"
                        :aria-label="t('chat.prevVersion')"
                        @click="switchVersion(ti, -1)"
                      >
                        <ChevronLeft class="size-3.5" />
                      </button>
                      <span class="tabular-nums">
                        {{ t('chat.versionIndicator', { current: turn.active + 1, total: turn.versions.length }) }}
                      </span>
                      <button
                        class="hover-surface rounded p-0.5 disabled:opacity-30"
                        :disabled="turn.active === turn.versions.length - 1"
                        :aria-label="t('chat.nextVersion')"
                        @click="switchVersion(ti, 1)"
                      >
                        <ChevronRight class="size-3.5" />
                      </button>
                    </div>
                    <button
                      v-if="!chat.sending"
                      class="hover-surface rounded-md p-1 text-muted-foreground opacity-0 transition-opacity group-hover:opacity-100"
                      :aria-label="t('chat.editMessage')"
                      :title="t('chat.editMessage')"
                      @click="startEdit(ti)"
                    >
                      <Pencil class="size-3" />
                    </button>
                  </div>
                </template>

                <!-- Assistant response: grouped into prose + folded process blocks -->
                <div class="mt-2 space-y-3">
                  <template
                    v-for="(seg, si) in groupResponse(activeVersion(turn).response)"
                    :key="si"
                  >
                    <DirectiveRenderer
                      v-if="seg.kind === 'text'"
                      :text="seg.text"
                      @open="openSymbol"
                      @open-portfolio="openPortfolio"
                      @open-link="openLink"
                    />
                    <AskForm
                      v-else-if="seg.kind === 'ask'"
                      :ask-id="seg.ask.askId"
                      :questions="seg.ask.questions"
                      :answers="seg.ask.answers"
                      :pending="chat.sending"
                      @submit="submitAnswer(seg.ask, $event)"
                    />
                    <AgentProcessGroup
                      v-else
                      :steps="seg.steps"
                      :running="chat.sending && ti === turns.length - 1"
                    />
                  </template>
                  <!-- Static disclaimer under each answered turn (replaces the model-emitted line).
                       Hidden while the final turn is still streaming so it never appears mid-answer. -->
                  <p
                    v-if="responseHasText(turn) && !(chat.sending && ti === turns.length - 1)"
                    class="text-xs text-muted-foreground"
                  >
                    {{ t('chat.disclaimer') }}
                  </p>
                </div>
              </div>
            </template>
            <!-- Spacer to keep last message above the floating input bar -->
            <div class="h-24" />
          </div>
          </Transition>
        </div>
      </div>

      <!-- Right: Portfolio context -->
      <PortfolioSidebar />
    </div>
  </div>
</template>
