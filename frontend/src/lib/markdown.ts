// Markdown rendering for trusted backend content (chat answers and news article bodies).
// We only render content authored/curated by our own backend, so v-html on the rendered output is
// acceptable here. Do NOT feed arbitrary user input through.
//
// The single shared instance lives here; the matching visual style is the .md-prose class in
// index.css, applied by the MarkdownText component. Keep config and style changes together.
import MarkdownIt from 'markdown-it'
import i18n from '@/i18n'

const md = new MarkdownIt({
  html: false, // ignore raw HTML embedded in the markdown source
  linkify: true,
  breaks: true,
})

// CJK-aware emphasis. CommonMark's flanking rules classify every character as whitespace,
// punctuation, or "other" — but CJK ideographs and full-width punctuation count as "other", so a
// closing **…** that sits between a full-width bracket and a Han character (e.g. "（159937）**今")
// fails the right-flanking test and the literal asterisks leak into the output. We re-run the
// stock scanDelims with CJK code points additionally treated as punctuation, which makes emphasis
// open/close cleanly against Chinese text. ASCII behavior (English bold, snake_case, single *) is
// unchanged because those paths never hit the CJK branch.
function isCjkCharCode(code: number): boolean {
  return (
    (code >= 0x2e80 && code <= 0x2eff) || // CJK radicals
    (code >= 0x3000 && code <= 0x303f) || // CJK symbols & punctuation（，。「」 etc.）
    (code >= 0x3040 && code <= 0x30ff) || // kana
    (code >= 0x3400 && code <= 0x4dbf) || // CJK ext A
    (code >= 0x4e00 && code <= 0x9fff) || // CJK unified ideographs
    (code >= 0xf900 && code <= 0xfaff) || // CJK compatibility ideographs
    (code >= 0xff00 && code <= 0xffef) // full-width / half-width forms（）！？ etc.）
  )
}

const { isWhiteSpace, isPunctChar, isMdAsciiPunct } = md.utils
// markdown-it shares one State prototype across instances; we only ever construct the single `md`
// above, so overriding here is local in practice. Body mirrors the upstream scanDelims (incl. the
// surrogate-pair handling) verbatim, with isCjkCharCode folded into the two punctuation checks.
;(md.inline as unknown as { State: { prototype: Record<string, unknown> } }).State.prototype.scanDelims =
  function (this: { src: string; posMax: number }, start: number, canSplitWord: boolean) {
    const max = this.posMax
    const marker = this.src.charCodeAt(start)

    let lastChar: number
    if (start === 0) {
      lastChar = 0x20
    } else if (start === 1) {
      lastChar = this.src.charCodeAt(0)
      if ((lastChar & 0xf800) === 0xd800) {
          lastChar = 0xfffd
      }
    } else {
      lastChar = this.src.charCodeAt(start - 1)
      if ((lastChar & 0xfc00) === 0xdc00) {
        const highSurr = this.src.charCodeAt(start - 2)
        lastChar =
          (highSurr & 0xfc00) === 0xd800
            ? 0x10000 + ((highSurr - 0xd800) << 10) + (lastChar - 0xdc00)
            : 0xfffd
      } else if ((lastChar & 0xfc00) === 0xd800) {
        lastChar = 0xfffd
      }
    }

    let pos = start
    while (pos < max && this.src.charCodeAt(pos) === marker) {
        pos++
    }

    const count = pos - start

    let nextChar = pos < max ? this.src.charCodeAt(pos) : 0x20
    if ((nextChar & 0xfc00) === 0xd800) {
      const lowSurr = this.src.charCodeAt(pos + 1)
      nextChar =
        (lowSurr & 0xfc00) === 0xdc00
          ? 0x10000 + ((nextChar - 0xd800) << 10) + (lowSurr - 0xdc00)
          : 0xfffd
    } else if ((nextChar & 0xfc00) === 0xdc00) {
      nextChar = 0xfffd
    }

    const isLastPunctChar =
      isMdAsciiPunct(lastChar) || isPunctChar(String.fromCharCode(lastChar)) || isCjkCharCode(lastChar)
    const isNextPunctChar =
      isMdAsciiPunct(nextChar) || isPunctChar(String.fromCharCode(nextChar)) || isCjkCharCode(nextChar)

    const isLastWhiteSpace = isWhiteSpace(lastChar)
    const isNextWhiteSpace = isWhiteSpace(nextChar)

    const left_flanking =
      !isNextWhiteSpace && (!isNextPunctChar || isLastWhiteSpace || isLastPunctChar)
    const right_flanking =
      !isLastWhiteSpace && (!isLastPunctChar || isNextWhiteSpace || isNextPunctChar)

    const can_open = left_flanking && (canSplitWord || !right_flanking || isLastPunctChar)
    const can_close = right_flanking && (canSplitWord || !left_flanking || isNextPunctChar)

    return { can_open, can_close, length: count }
  }

// Open links in a new tab: rendered content links to external sources, so navigating away from the
// app in-place would be hostile. Add target/rel to every generated anchor, plus a localized title
// so hovering hints that the link opens in a new tab (the ↗ glyph after it — see .md-prose in
// index.css — is the visual affordance).
const defaultLinkOpen = md.renderer.rules.link_open
  ?? ((tokens, idx, options, _env, self) => self.renderToken(tokens, idx, options))
md.renderer.rules.link_open = (tokens, idx, options, env, self) => {
  tokens[idx].attrSet('target', '_blank')
  tokens[idx].attrSet('rel', 'noopener noreferrer')
  tokens[idx].attrSet('title', i18n.global.t('common.openInNewTab'))
  return defaultLinkOpen(tokens, idx, options, env, self)
}

// Wrap tables in a horizontally scrollable container so a wide financial table never forces the whole
// prose column to overflow on narrow viewports.
md.renderer.rules.table_open = () => '<div class="md-table-wrap">\n<table>\n'
md.renderer.rules.table_close = () => '</table>\n</div>\n'

// GitHub/Obsidian-flavored callouts (alerts). A blockquote whose first line is `> [!WARNING]`
// (optionally followed by a custom title) renders as a styled callout instead of a plain quote, so
// the model can highlight a conclusion or a risk in place — the body stays full markdown.
// Implemented as a blockquote transform (not a directive) because a callout IS prose: it must keep
// inline bold/links/lists, and it streams line-by-line without waiting for a fence to close.
const ALERT_RE = /^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]\s*(.*)$/i

// Default titles, Chinese-first to match the app's language mandate; a custom title after the marker
// (e.g. `> [!WARNING] 估值偏高`) overrides these.
const CALLOUT_TITLES: Record<string, string> = {
  note: '注释',
  tip: '提示',
  important: '重要',
  warning: '警告',
  caution: '谨慎',
}

const CALLOUT_ICONS: Record<string, string> = {
  note:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/></svg>',
  tip:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M15 14c.2-1 .7-1.7 1.5-2.5 1-.9 1.5-2.2 1.5-3.5A6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5"/><path d="M9 18h6"/><path d="M10 22h4"/></svg>',
  important:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 9v4"/><path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><path d="M12 17h.01"/></svg>',
  warning:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/></svg>',
  caution:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/></svg>',
}

// Runs before `inline` so we edit the raw inline content (the marker line) before it is tokenized
// into children; tagging the blockquote and injecting the title token here both survive rendering.
md.core.ruler.before('inline', 'gfm_callouts', (state) => {
  const tokens = state.tokens
  for (let i = 0; i < tokens.length; i++) {
    if (tokens[i].type !== 'blockquote_open') {
      continue
    }
    // The blockquote's first paragraph: blockquote_open, paragraph_open, inline.
    const inline = tokens[i + 2]
    if (!inline || inline.type !== 'inline') {
      continue
    }
    const firstLine = inline.content.split('\n', 1)[0]
    const match = ALERT_RE.exec(firstLine)
    if (!match) {
      continue
    }
    const type = match[1].toLowerCase()
    const customTitle = match[2].trim()
    tokens[i].attrJoin('class', `md-callout md-callout-${type}`)
    // Drop the marker line from the body; the remaining lines stay as the callout's prose.
    const newlineIndex = inline.content.indexOf('\n')
    inline.content = newlineIndex === -1 ? '' : inline.content.slice(newlineIndex + 1)
    const title = customTitle || CALLOUT_TITLES[type]
    const icon = CALLOUT_ICONS[type] || ''
    const titleToken = new state.Token('html_block', '', 0)
    titleToken.content =
      `<div class="md-callout-title">${icon}<span>${md.utils.escapeHtml(title)}</span></div>\n`
    tokens.splice(i + 1, 0, titleToken)
  }
})

export function renderMarkdown(source: string | null | undefined): string {
  if (!source) {
      return ''
  }
  return md.render(source)
}
