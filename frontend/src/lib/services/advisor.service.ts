import {apiGet, getStoredToken} from '../api'
import type {ChatMessageView, ConversationView, Page} from '../types'

export interface ToolEvent {
  phase: 'start' | 'end'
  name: string
  args?: string
  resultPreview?: string
}

export interface StreamCallbacks {
  onToken: (chunk: string) => void
  onThinking: (chunk: string) => void
  onToolEvent: (event: ToolEvent) => void
  onConversationId: (id: string) => void
  onError: (error: string) => void
  onDone: () => void
}

export const advisorApi = {
  chatStream: async (question: string, conversationId: string | undefined, callbacks: StreamCallbacks, signal?: AbortSignal, context?: string) => {
    const token = getStoredToken()
    const res = await fetch('/api/v1/advisor/chat', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify({ question, conversationId, context: context || undefined }),
      signal,
    })
    if (!res.ok) {
      callbacks.onError(`HTTP ${res.status}`)
      callbacks.onDone()
      return
    }
    const reader = res.body?.getReader()
    if (!reader) {
      callbacks.onError('No response body')
      callbacks.onDone()
      return
    }
    const decoder = new TextDecoder()
    let buffer = ''

    const dispatch = (json: string) => {
      if (!json.trim()) {
          return
      }
      try {
        const event = JSON.parse(json)
        switch (event.type) {
          case 'token':
            callbacks.onToken(event.text ?? '')
            break
          case 'thinking':
            callbacks.onThinking(event.text ?? '')
            break
          case 'tool':
            callbacks.onToolEvent({
              phase: event.phase,
              name: event.name,
              args: event.args,
              resultPreview: event.resultPreview,
            })
            break
          case 'done':
            callbacks.onConversationId(event.conversationId)
            break
          case 'error':
            callbacks.onError(event.message ?? 'Unknown error')
            break
        }
      } catch { /* ignore malformed JSON */ }
    }

    try {
      while (true) {
        const { done, value } = await reader.read()
        if (done) {
            break
        }
        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split('\n')
        buffer = lines.pop() ?? ''
        for (const rawLine of lines) {
          const line = rawLine.replace(/\r$/, '')
          if (line === '' || line.startsWith(':')) {
              continue
          }
          if (line.startsWith('data:')) {
            dispatch(line.slice(5))
          }
        }
      }
    } catch (e) {
      callbacks.onError(e instanceof Error ? e.message : 'Stream read error')
    } finally {
      try { buffer += decoder.decode() } catch { /* ignore */ }
      if (buffer.trim()) {
        const trailing = buffer.replace(/\r$/, '')
        if (trailing.startsWith('data:')) {
          dispatch(trailing.slice(5))
        }
      }
      reader.releaseLock()
    }
    callbacks.onDone()
  },
  conversations: (page = 0, size = 20) =>
    apiGet<Page<ConversationView>>('/advisor/conversations', { page, size }),
  messages: (id: string) =>
    apiGet<ChatMessageView[]>(`/advisor/conversations/${id}/messages`),
}
