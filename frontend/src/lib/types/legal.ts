export interface LegalDocumentVo {
    key: string;
    title: string;
    summary: string;
    requiredForRegistration: boolean;
}

export interface LegalDocumentDetailVo extends LegalDocumentVo {
    language: string;
    content: string;
    published: boolean;
}

export interface LegalDocumentBundleVo {
    key: string;
    requiredForRegistration: boolean;
    translations: LegalDocumentDetailVo[];
}

export interface LegalDocumentTranslationUpdateRequest {
    language: string;
    title: string;
    summary: string;
    content: string;
    published: boolean;
}

export interface LegalDocumentUpdateRequest {
    requiredForRegistration: boolean;
    translations: LegalDocumentTranslationUpdateRequest[];
}
