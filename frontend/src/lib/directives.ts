import type { ChatDirective } from './types'

/**
 * A parsed segment of an assistant message: either a run of markdown prose, or an inline directive
 * widget that was embedded in the text via a ```directive fenced block.
 */
export type MessageSegment =
  | { kind: 'markdown'; text: string }
  | { kind: 'directive'; directive: ChatDirective }

/**
 * Matches a complete ```directive ... ``` fenced block. The body is the JSON between the fences.
 * Non-greedy so adjacent blocks do not merge.
 */
const DIRECTIVE_FENCE = /```directive[^\n]*\n([\s\S]*?)\n?```/g

/**
 * The opening marker of a directive fence, used to detect a not-yet-closed block while streaming.
 */
const DIRECTIVE_OPENER = '```directive'

/**
 * Splits an assistant message into ordered markdown / directive segments so each embedded widget
 * renders exactly where the model placed it.
 *
 * Streaming-safe: a trailing directive fence that has not been closed yet is withheld (the prose
 * before it still renders), so a half-arrived JSON block is never shown as raw text or parsed early.
 * A closed fence whose body is not valid JSON falls back to rendering the raw block as markdown,
 * so malformed output degrades instead of disappearing.
 */
export function parseMessageSegments(text: string): MessageSegment[] {
  if (!text) {
    return []
  }
  const segments: MessageSegment[] = []
  let lastIndex = 0
  let match: RegExpExecArray | null
  DIRECTIVE_FENCE.lastIndex = 0
  while ((match = DIRECTIVE_FENCE.exec(text)) !== null) {
    pushMarkdown(segments, text.slice(lastIndex, match.index))
    const directive = parseDirective(match[1])
    if (directive) {
      segments.push({ kind: 'directive', directive })
    } else {
      pushMarkdown(segments, match[0])
    }
    lastIndex = match.index + match[0].length
  }

  let tail = text.slice(lastIndex)
  // A directive opener with no closing fence is still streaming in; hold it back until it closes.
  const openIndex = tail.indexOf(DIRECTIVE_OPENER)
  if (openIndex >= 0) {
    tail = tail.slice(0, openIndex)
  }
  pushMarkdown(segments, tail)
  return segments
}

function pushMarkdown(segments: MessageSegment[], text: string): void {
  if (text.trim().length === 0) {
    return
  }
  segments.push({ kind: 'markdown', text })
}

function parseDirective(body: string): ChatDirective | null {
  const trimmed = body.trim()
  if (!trimmed.startsWith('{')) {
    return null
  }
  try {
    const parsed = JSON.parse(trimmed)
    if (parsed && typeof parsed === 'object' && typeof parsed.type === 'string') {
      return parsed as ChatDirective
    }
  } catch {
    // Malformed or still-incomplete JSON; caller renders the raw block instead.
  }
  return null
}
