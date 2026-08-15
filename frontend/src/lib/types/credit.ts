export interface AiCreditBalance {
  availableCredits: string
  reservedCredits: string
  refundableCredits: string
}

export interface AiCreditUserOverview {
  balance: AiCreditBalance
  purchaseEnabled: boolean
  refundEnabled: boolean
}

export interface AiCreditLedgerEntry {
  resourceId: string
  type: string
  amountCredits: string
  description: string
  modelResourceId: string | null
  inputTokens: number | null
  outputTokens: number | null
  createdAt: string
}

export interface AiCreditLedgerPage {
  entries: AiCreditLedgerEntry[]
  nextCursor: string | null
}

export interface AiCreditOffer {
  resourceId: string
  type: string
  displayOrder: number
  priceAmount: string
  priceCurrency: string
  baseCredits: string
  validityDays: number | null
  maximumPurchasesPerUser: number | null
}

export interface AdminAiCreditPolicy {
  accountingMode: 'DISABLED' | 'OBSERVE' | 'ENFORCED'
  purchaseEnabled: boolean
  refundEnabled: boolean
  manualGrantEnabled: boolean
  scheduledTaskChargingEnabled: boolean
  reservationExpirySeconds: number
  lowBalanceCredits: string
}

export interface AdminAiCreditStrategyJson {
  json: string
}
