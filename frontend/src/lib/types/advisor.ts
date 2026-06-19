/**
 * An inline directive embedded in an assistant message via a ```directive fenced JSON block.
 * The model places it in its prose; the frontend renders the matching widget in that position.
 * Discriminated by `type`. `instrumentId` / `instrumentIds` carry canonical ids (TYPE.code).
 */
export type ChatDirective =
  | { type: 'chart'; instrumentId: string; period?: string }
  | { type: 'instrument'; instrumentId: string }
  | { type: 'portfolio' }
  | { type: 'calendar'; instrumentId: string }
  | { type: 'compare'; instrumentIds: string[]; period?: string }

export interface ConversationView {
  id: string
  userId: number
  title: string
  createdAt: string
  updatedAt: string
  pinned: boolean
}

export interface ContentBlock {
  type: 'text' | 'thinking' | 'tool_call' | 'tool_result'
  text?: string
  toolName?: string
  toolArgs?: string
  toolResult?: string
}

export interface ChatMessageContent {
  blocks: ContentBlock[]
}

export interface TokenUsage {
  model?: string
  inputTokens?: number
  outputTokens?: number
  totalTokens?: number
}

export interface ChatMessageView {
  id: string
  conversationId: string
  role: 'user' | 'assistant'
  content: ChatMessageContent
  createdAt: string
  // Conversation-tree / edit-branch metadata. Sibling user messages sharing a parentId are the edit
  // versions of one turn; activeChildId is the selected child; onActivePath marks the rows currently
  // shown (the chain selected through every branch point).
  parentId: string | null
  activeChildId: string | null
  onActivePath: boolean
  // Token usage of the turn (assistant rows only; null for user rows), for the context-usage display.
  usage?: TokenUsage | null
}

// Active model name and its context window in tokens, for the context-usage display.
export interface ModelInfo {
  modelName: string
  contextWindow: number
}
