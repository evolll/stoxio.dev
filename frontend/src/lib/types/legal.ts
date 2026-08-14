export interface LegalDocumentVo {
  key: string
  title: string
  summary: string
  requiredForRegistration: boolean
}

export interface LegalDocumentDetailVo extends LegalDocumentVo {
  content: string
  published: boolean
}

export interface LegalDocumentUpdateRequest {
  title: string
  summary: string
  content: string
  published: boolean
  requiredForRegistration: boolean
}
