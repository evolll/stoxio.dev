import {apiGet} from '../api'
import type {NewsItem} from '../types'

export const newsApi = {
  byId: (newsId: string) =>
    apiGet<NewsItem>(`/news/${newsId}`),
  bySymbol: (instrumentId: string, limit = 10) =>
    apiGet<NewsItem[]>('/news', { instrumentId, limit }),
  byCategory: (category: string, limit = 10) =>
    apiGet<NewsItem[]>('/news', { category, limit }),
  search: (keyword: string, limit = 10) =>
    apiGet<NewsItem[]>('/news', { q: keyword, limit }),
}
