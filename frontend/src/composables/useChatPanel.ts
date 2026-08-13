import {computed, effectScope, nextTick, onActivated, onMounted, ref, shallowRef, watch, watchEffect, type EffectScope} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRoute, useRouter} from 'vue-router'
import {toast} from 'vue-sonner'
import {advisorApi} from '@/lib/services'
import type {AskAnswer, AskEvent, AskQuestion, ToolEvent} from '@/lib/services/advisor.service'
import {useChatStore} from '@/stores/chat'
import type {ChatMessageView, ContextUsage, ConversationView, DirectiveSnapshot} from '@/lib/types'
import type ConversationList from '@/components/chat/ConversationList.vue'

interface TextMessage {
  type: 'text'
  role: 'assistant'
  text: string
  messageId?: string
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

interface AskMessage {
  type: 'ask'
  askId: string
  questions: AskQuestion[]
  answers?: AskAnswer[]
}

type ResponseMessage = TextMessage | ThinkingMessage | ToolMessage | AskMessage

interface TurnVersion {
  userText: string
  userContext?: string
  response: ResponseMessage[]
  messageId?: string
  parentId?: string | null
}

interface Turn {
  versions: TurnVersion[]
  active: number
}

type ResponseSegment =
  | { kind: 'text'; text: string; messageId?: string }
  | { kind: 'process'; steps: (ThinkingMessage | ToolMessage)[] }
  | { kind: 'ask'; ask: AskMessage }

interface UseChatPanelOptions {
  lifecycle?: boolean
}

const TITLE_HINT_MAX_LENGTH = 36
const TITLE_REFRESH_DELAYS = [800, 1800, 3500, 6500, 10000, 15000]
const CONTEXT_USAGE_REFRESH_DELAYS = [1200, 3000, 7000]
const ROOT_HISTORY_KEY = '__root__'

const turns = ref<Turn[]>([])
const directiveSnapshots = ref<Map<string, Map<number, DirectiveSnapshot>>>(new Map())
const input = shallowRef('')
const scrollEl = shallowRef<HTMLElement | null>(null)
const showHistory = shallowRef(false)
const userScrolledUp = shallowRef(false)
const historyRef = shallowRef<InstanceType<typeof ConversationList> | null>(null)
const editingTurn = shallowRef(-1)
const editingText = shallowRef('')
const lastConversation = shallowRef<ConversationView | null>(null)

let abortController: AbortController | null = null
let stopping = false
let activeTitleHint: string | null = null
let sharedScope: EffectScope | null = null
let conversationLoadToken = 0

export function useChatPanel(options: UseChatPanelOptions = {}) {
  const route = useRoute()
  const router = useRouter()
  const { t } = useI18n()
  const chat = useChatStore()

  const hasMessages = computed(() => turns.value.length > 0)

  function activeVersion(turn: Turn): TurnVersion {
    return turn.versions[turn.active]
  }

  function streamingResponse(): ResponseMessage[] | null {
    const turn = turns.value[turns.value.length - 1]
    return turn ? activeVersion(turn).response : null
  }

  function groupResponse(response: ResponseMessage[]): ResponseSegment[] {
    const segments: ResponseSegment[] = []
    let group: (ThinkingMessage | ToolMessage)[] = []

    function flush() {
      if (group.length > 0) {
        segments.push({ kind: 'process', steps: group })
        group = []
      }
    }

    for (const message of response) {
      if (message.type === 'text') {
        flush()
        segments.push({ kind: 'text', text: message.text, messageId: message.messageId })
      } else if (message.type === 'ask') {
        flush()
        segments.push({ kind: 'ask', ask: message })
      } else {
        group.push(message)
      }
    }
    flush()
    return segments
  }

  function responseHasText(turn: Turn): boolean {
    return activeVersion(turn).response.some((message) => message.type === 'text' && message.text.trim().length > 0)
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
    const element = scrollEl.value
    if (!element) {
      return
    }
    const atBottom = element.scrollHeight - element.scrollTop - element.clientHeight < 80
    userScrolledUp.value = !atBottom
  }

  function resetConversation() {
    turns.value = []
    directiveSnapshots.value = new Map()
    chat.conversationId = undefined
    chat.setContextTokens(null)
    chat.selectDefaultModel()
    input.value = ''
    editingTurn.value = -1
    editingText.value = ''
  }

  function newChat() {
    resetConversation()
    if (route.meta.agent) {
      router.push({ name: 'agent' })
    }
  }

  function onConversationDeleted(id: string) {
    if (chat.conversationId === id) {
      resetConversation()
      if (route.meta.agent) {
        router.replace({ name: 'agent' })
      }
    }
  }

  async function selectConversation(id: string) {
    if (route.meta.agent) {
      if (id === route.params.conversationId) {
        showHistory.value = false
        return
      }
      await router.push({ name: 'agent-conversation', params: { conversationId: id } })
      return
    }
    await loadConversation(id)
  }

  async function loadConversation(id: string) {
    if (id === chat.conversationId) {
      showHistory.value = false
      return
    }
    if (chat.sending) {
      detachStream()
    }
    const loadToken = ++conversationLoadToken
    try {
      const history = await advisorApi.messages(id)
      if (loadToken !== conversationLoadToken) {
        return
      }
      turns.value = mapHistoryToTurns(history)
      selectModelFromHistory(history)
      await refreshDirectiveSnapshots(id)
      if (loadToken !== conversationLoadToken) {
        return
      }
      chat.conversationId = id
      chat.setContextTokens(null)
      await refreshContextUsage(id)
      if (loadToken !== conversationLoadToken) {
        return
      }
      userScrolledUp.value = false
      showHistory.value = false
      await scrollToBottom(true)
      await attachResumeStream(id)
    } catch {
      // History loading is non-critical; keep the current conversation visible.
    }
  }

  function routeConversationId(): string | undefined {
    const conversationId = route.params.conversationId
    return typeof conversationId === 'string' ? conversationId : undefined
  }

  async function syncConversationFromRoute() {
    if (!route.meta.agent) {
      return
    }
    const conversationId = routeConversationId()
    if (conversationId) {
      await loadConversation(conversationId)
      return
    }
    if (chat.conversationId) {
      conversationLoadToken += 1
      resetConversation()
    }
  }

  function replaceConversationRoute(conversationId: string) {
    if (route.meta.agent && route.params.conversationId !== conversationId) {
      router.replace({ name: 'agent-conversation', params: { conversationId } })
    }
  }

  async function refreshDirectiveSnapshots(conversationId = chat.conversationId) {
    if (!conversationId) {
      directiveSnapshots.value = new Map()
      return
    }
    try {
      directiveSnapshots.value = snapshotsByMessage(await advisorApi.snapshots(conversationId))
    } catch {
      directiveSnapshots.value = new Map()
    }
  }

  function snapshotsByMessage(snapshots: DirectiveSnapshot[]): Map<string, Map<number, DirectiveSnapshot>> {
    const result = new Map<string, Map<number, DirectiveSnapshot>>()
    for (const snapshot of snapshots) {
      const messageSnapshots = result.get(snapshot.messageId) ?? new Map<number, DirectiveSnapshot>()
      messageSnapshots.set(snapshot.directiveIndex, snapshot)
      result.set(snapshot.messageId, messageSnapshots)
    }
    return result
  }

  async function refreshContextUsage(conversationId = chat.conversationId) {
    if (!conversationId) {
      chat.setContextTokens(null)
      return
    }
    try {
      const usage = await advisorApi.contextUsage(conversationId, chat.modelResourceId)
      if (chat.conversationId === conversationId) {
        chat.setContextTokens(usage.tokens ?? null)
      }
    } catch {
      // Keep the last known value.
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

  function detachStream() {
    stopping = true
    if (abortController) {
      abortController.abort()
      abortController = null
    }
    chat.sending = false
    chat.clearStopHandler()
  }

  function mapHistoryToTurns(history: ChatMessageView[]): Turn[] {
    const groups = new Map<string, ChatMessageView[]>()
    for (const message of history) {
      if (message.role !== 'user') {
        continue
      }
      const key = groupKey(message)
      const list = groups.get(key) ?? []
      list.push(message)
      groups.set(key, list)
    }
    for (const list of groups.values()) {
      list.sort((left, right) => left.createdAt.localeCompare(right.createdAt))
    }

    const result: Turn[] = []
    let current = history.find((message) => message.role === 'user' && message.parentId == null && message.onActivePath)
    const visited = new Set<string>()
    while (current && !visited.has(current.id)) {
      visited.add(current.id)
      result.push(turnFor(current, groups, history))
      const assistant = activeAssistantOf(current, history)
      current = assistant ? nextActiveUser(assistant, history) : undefined
    }
    return result
  }

  function selectModelFromHistory(history: ChatMessageView[]) {
    let latest: ChatMessageView | undefined
    for (const message of history) {
      if (message.role !== 'assistant' || !message.onActivePath || !message.usage?.modelResourceId) {
        continue
      }
      if (!latest || message.createdAt > latest.createdAt) {
        latest = message
      }
    }
    chat.setModelResourceId(latest?.usage?.modelResourceId ?? chat.defaultModelResourceId())
  }

  function groupKey(message: ChatMessageView): string {
    return message.parentId ?? ROOT_HISTORY_KEY
  }

  function activeAssistantOf(userMessage: ChatMessageView, history: ChatMessageView[]): ChatMessageView | undefined {
    return history.find((message) => message.role === 'assistant' && message.parentId === userMessage.id && message.onActivePath)
  }

  function nextActiveUser(assistant: ChatMessageView, history: ChatMessageView[]): ChatMessageView | undefined {
    return history.find((message) => message.role === 'user' && message.parentId === assistant.id && message.onActivePath)
  }

  function turnFor(activeUser: ChatMessageView, groups: Map<string, ChatMessageView[]>, history: ChatMessageView[]): Turn {
    const group = groups.get(groupKey(activeUser)) ?? [activeUser]
    const versions = group.map((userMessage) => {
      const assistant = history.find((message) => message.role === 'assistant' && message.parentId === userMessage.id)
      return {
        userText: userTextOf(userMessage),
        response: assistant ? mapAssistantBlocks(assistant) : [],
        messageId: userMessage.id,
        parentId: userMessage.parentId,
      }
    })
    const active = Math.max(0, group.findIndex((userMessage) => userMessage.id === activeUser.id))
    return { versions, active }
  }

  function userTextOf(message: ChatMessageView): string {
    return message.content.blocks
      .filter((block) => block.type === 'text' && block.text)
      .map((block) => block.text)
      .join('')
  }

  function mapAssistantBlocks(message: ChatMessageView): ResponseMessage[] {
    const result: ResponseMessage[] = []
    const blocks = message.content.blocks
    let index = 0
    while (index < blocks.length) {
      const block = blocks[index]
      switch (block.type) {
        case 'thinking':
          if (block.text) {
            result.push({ type: 'thinking', text: block.text })
          }
          break
        case 'tool_call': {
          const next = blocks[index + 1]
          const preview = next?.type === 'tool_result' ? next.toolResult : undefined
          if (isAskToolName(block.toolName)) {
            const ask = parseAskMessage(block.toolArgs, next?.type === 'tool_result' ? next.toolResult : undefined)
            if (ask) {
              result.push(ask)
              if (next?.type === 'tool_result') {
                index += 1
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
            index += 1
          }
          break
        }
        case 'tool_result':
          break
        case 'text':
          if (block.text) {
            result.push({ type: 'text', role: 'assistant', text: block.text, messageId: message.id })
          }
          break
      }
      index += 1
    }
    return result
  }

  function parseAskMessage(args: string | undefined, result: string | undefined): AskMessage | null {
    if (!args) {
      return null
    }
    try {
      const parsed = JSON.parse(args) as { askId?: unknown; questions?: unknown }
      if (!Array.isArray(parsed.questions)) {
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

  function isAskToolName(name: string | undefined): boolean {
    return name === 'user_ask' || name === 'askUser'
  }

  function parseQuestions(rawQuestions: unknown[]): AskQuestion[] {
    return rawQuestions
      .filter(isQuestionLike)
      .map((question, index) => ({
        id: typeof question.id === 'string' && question.id.length > 0 ? question.id : `question-${index + 1}`,
        question: question.question,
        inputType: question.inputType ?? 'SINGLE',
        options: Array.isArray(question.options) ? question.options : [],
        allowCustom: question.allowCustom === true,
        placeholder: question.placeholder,
      }))
  }

  function isQuestionLike(question: unknown): question is AskQuestion {
    return Boolean(question) && typeof (question as { question?: unknown }).question === 'string'
  }

  function parseAnswers(result: string | undefined): AskAnswer[] | undefined {
    if (!result) {
      return undefined
    }
    try {
      const parsed = JSON.parse(result) as { answers?: unknown }
      if (!Array.isArray(parsed.answers)) {
        return []
      }
      return parsed.answers.filter(isAnswerLike).map((answer) => ({
        questionId: answer.questionId,
        selectedLabels: Array.isArray(answer.selectedLabels) ? answer.selectedLabels : [],
        text: answer.text,
      }))
    } catch {
      return undefined
    }
  }

  function isAnswerLike(answer: unknown): answer is AskAnswer {
    return Boolean(answer) && typeof (answer as { questionId?: unknown }).questionId === 'string'
  }

  async function continueLast() {
    const last = lastConversation.value
    if (last) {
      await selectConversation(last.id)
    }
  }

  function stopGeneration() {
    stopping = true
    const id = chat.conversationId
    if (id) {
      advisorApi.stop(id).catch(() => undefined)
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

  function rollbackLastTurn() {
    const turn = turns.value[turns.value.length - 1]
    if (!turn) {
      return
    }
    input.value = activeVersion(turn).userText

    if (turn.versions.length > 1) {
      turn.versions.pop()
      turn.active = turn.versions.length - 1
    } else {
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

  async function confirmEdit(turnIndex: number) {
    const text = editingText.value.trim()
    if (!text || chat.sending) {
      return
    }
    const turn = turns.value[turnIndex]
    const edited = activeVersion(turn)
    const context = edited.userContext
    const parentMessageId = edited.parentId ?? undefined
    cancelEdit()
    turns.value = turns.value.slice(0, turnIndex + 1)
    turn.versions.push({ userText: text, userContext: context, response: [], parentId: edited.parentId })
    turn.active = turn.versions.length - 1
    await runGeneration(text, context, false, parentMessageId)
    await reloadTree()
  }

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
        selectModelFromHistory(tree)
        await refreshDirectiveSnapshots(conversationId)
        await refreshContextUsage(conversationId)
        return
      } catch {
        // Fall back to a local switch if the persisted branch update fails.
      }
    }
    turn.active = next
  }

  async function reloadTree() {
    const id = chat.conversationId
    if (!id) {
      return
    }
    try {
      const history = await advisorApi.messages(id)
      turns.value = mapHistoryToTurns(history)
      selectModelFromHistory(history)
      await refreshDirectiveSnapshots(id)
      await refreshContextUsage(id)
    } catch {
      // Keep the optimistic local state on load failure.
    }
  }

  async function send(question?: string, context?: string) {
    const q = question?.trim() || input.value.trim()
    if (!q || chat.sending) {
      return
    }
    if (!chat.modelResourceId || chat.modelUnavailable) {
      toast.error(t('model.unavailable'))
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
    await reloadTree()
    if (wasNewConversation && chat.conversationId) {
      if (titleHint) {
        historyRef.value?.applyTitleHint(chat.conversationId, titleHint)
      }
      scheduleTitleRefresh(chat.conversationId)
    }
  }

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
        const previous = response[response.length - 1]
        if (previous && previous.type === 'thinking') {
          previous.text += chunk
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
          const toolMessage = [...response].reverse().find(
            (message) => message.type === 'tool' && message.name === event.name && message.phase === 'start',
          )
          if (toolMessage && toolMessage.type === 'tool') {
            toolMessage.phase = 'end'
            toolMessage.resultPreview = event.resultPreview
          }
        }
        scrollToBottom()
      },
      onConversationId(id: string) {
        chat.conversationId = id
        replaceConversationRoute(id)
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
        chat.loadModels(true)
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

  async function runGeneration(q: string, context: string | undefined, scrollFirst: boolean, parentMessageId?: string) {
    stopping = false
    userScrolledUp.value = false
    if (scrollFirst) {
      await scrollToBottom(true)
    }

    chat.sending = true
    abortController = new AbortController()
    chat.registerStopHandler(stopGeneration)

    await advisorApi.chatStream(
      q,
      chat.conversationId,
      streamCallbacks(),
      abortController.signal,
      context,
      parentMessageId,
      chat.modelResourceId,
    )
  }

  async function submitAnswer(ask: AskMessage, answers: AskAnswer[]) {
    const conversationId = chat.conversationId
    if (!conversationId || chat.sending || answers.length === 0) {
      return
    }
    if (!chat.modelResourceId || chat.modelUnavailable) {
      toast.error(t('model.unavailable'))
      return
    }
    ask.answers = answers
    stopping = false
    userScrolledUp.value = false
    await scrollToBottom(true)
    chat.sending = true
    abortController = new AbortController()
    chat.registerStopHandler(stopGeneration)
    await advisorApi.answer(
      conversationId,
      answers,
      ask.askId,
      streamCallbacks(),
      abortController.signal,
      chat.modelResourceId,
    )
    await reloadTree()
  }

  async function resumeActiveStreamIfAny() {
    if (chat.sending) {
      return
    }
    const id = chat.peekActiveStream()
    if (!id) {
      return
    }
    try {
      const history = await advisorApi.messages(id)
      turns.value = mapHistoryToTurns(history)
      selectModelFromHistory(history)
      await refreshDirectiveSnapshots(id)
      chat.conversationId = id
      chat.setContextTokens(null)
      await refreshContextUsage(id)
    } catch {
      chat.clearActiveStream()
      return
    }
    await attachResumeStream(id)
  }

  async function attachResumeStream(id: string) {
    if (!chat.generatingIds.has(id)) {
      await scrollToBottom(true)
      return
    }
    const lastTurn = turns.value[turns.value.length - 1]
    if (!lastTurn) {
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
      chat.sending = false
      abortController = null
      chat.clearStopHandler()
      chat.clearActiveStream()
      if (result === 'no-active-stream') {
        try {
          const history = await advisorApi.messages(id)
          turns.value = mapHistoryToTurns(history)
          selectModelFromHistory(history)
          await refreshDirectiveSnapshots(id)
          await scrollToBottom(true)
        } catch {
          // Keep the transcript already loaded before the resume attempt.
        }
      }
    }
  }

  function openSymbol(symbol: string) {
    router.push({ name: 'instrument', params: { instrumentId: symbol } })
  }

  function openPortfolio() {
    router.push({ name: 'portfolio' })
  }

  function openLink(link: string) {
    if (link.startsWith('http://') || link.startsWith('https://')) {
      window.open(link, '_blank', 'noopener,noreferrer')
      return
    }
    openSymbol(link)
  }

  function consumeAndSend(): boolean {
    const pending = chat.consumePending()
    if (pending) {
      send(pending.question, pending.context ?? undefined)
      return true
    }
    return false
  }

  function ensureSharedWatchers() {
    if (sharedScope) {
      return
    }
    sharedScope = effectScope(true)
    sharedScope.run(() => {
      watchEffect(() => {
        const conversation = historyRef.value?.lastConversation ?? null
        if (conversation) {
          lastConversation.value = conversation
        }
      })
      watch(() => chat.pendingQuestion, (question) => {
        if (!question) {
          return
        }
        consumeAndSend()
      })
      watch(() => chat.modelResourceId, () => {
        refreshContextUsage()
      })
      watch(
        () => route.fullPath,
        () => {
          syncConversationFromRoute()
        },
      )
    })
  }

  ensureSharedWatchers()

  if (options.lifecycle !== false) {
    onMounted(async () => {
      chat.bindGeneratingStatus()
      await syncConversationFromRoute()
      if (consumeAndSend()) {
        return
      }
      if (!routeConversationId()) {
        await resumeActiveStreamIfAny()
      }
    })

    onActivated(() => {
      consumeAndSend()
    })
  }

  return {
    turns,
    directiveSnapshots,
    input,
    scrollEl,
    showHistory,
    userScrolledUp,
    historyRef,
    editingTurn,
    editingText,
    lastConversation,
    hasMessages,
    activeVersion,
    groupResponse,
    responseHasText,
    scrollToBottom,
    onScroll,
    newChat,
    onConversationDeleted,
    selectConversation,
    refreshContextUsage,
    continueLast,
    stopGeneration,
    startEdit,
    cancelEdit,
    confirmEdit,
    switchVersion,
    send,
    submitAnswer,
    openSymbol,
    openPortfolio,
    openLink,
  }
}
