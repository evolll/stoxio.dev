import { apiGet } from "../api";
import type { NewsItem, Page } from "../types";

export const newsApi = {
    byId: (newsId: string) => apiGet<NewsItem>(`/news/${newsId}`),
    byInstrument: (instrumentId: string, page = 0, size = 10) =>
        apiGet<Page<NewsItem>>("/news", { instrumentId, page, size }),
    byCategory: (category: string, page = 0, size = 10) => apiGet<Page<NewsItem>>("/news", { category, page, size }),
    search: (keyword: string, page = 0, size = 10) => apiGet<Page<NewsItem>>("/news", { q: keyword, page, size }),
};
