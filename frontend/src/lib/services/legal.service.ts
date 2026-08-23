import { apiGet } from "../api";
import type { LegalDocumentDetailVo, LegalDocumentVo } from "../types";

export const legalApi = {
    documents: (language: string) => apiGet<LegalDocumentVo[]>("/legal/documents", { language }),
    document: (documentKey: string, language: string) =>
        apiGet<LegalDocumentDetailVo>(`/legal/documents/${encodeURIComponent(documentKey)}`, { language }),
};
