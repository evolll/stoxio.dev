import { apiGet } from '../api'
import type { NewsItem } from '../types'

export const newsApi = {
  byId: (id: string) =>
    apiGet<NewsItem>(`/news/${id}`),
  bySymbol: (symbol: string, limit = 10) =>
    apiGet<NewsItem[]>(`/news/symbol/${symbol}`, { limit }),
  byCategory: (category: string, limit = 10) =>
    apiGet<NewsItem[]>(`/news/category/${category}`, { limit }),
  search: (keyword: string, limit = 10) =>
    apiGet<NewsItem[]>('/news/search', { keyword, limit }),
}
