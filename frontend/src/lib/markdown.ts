// Markdown rendering for trusted backend content (e.g. news article bodies).
// We only render content authored/curated by our own backend, so v-html on the
// rendered output is acceptable here. Do NOT feed arbitrary user input through.
import MarkdownIt from 'markdown-it'

const md = new MarkdownIt({
  html: false, // ignore raw HTML embedded in the markdown source
  linkify: true,
  breaks: true,
})

export function renderMarkdown(source: string | null | undefined): string {
  if (!source) {
      return ''
  }
  return md.render(source)
}
