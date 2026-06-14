export interface NewsItem {
  id?: string
  title: string
  summary: string
  content?: string
  source: string
  publishedAt: string
  url?: string
  symbol?: string
  category?: string
  // Optional, additive: an article can be linked to many symbols via the
  // market_news_symbol join, so a future response may carry the full set.
  symbols?: string[]
}
