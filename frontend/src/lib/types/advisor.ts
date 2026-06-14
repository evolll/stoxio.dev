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

export interface ChatMessageView {
  id: string
  conversationId: string
  role: string
  content: ChatMessageContent
  createdAt: string
}
