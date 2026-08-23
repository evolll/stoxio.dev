export interface AiCreditBalance {
    availableCredits: string;
    reservedCredits: string;
    refundableCredits: string;
}

export interface AiCreditUserOverview {
    balance: AiCreditBalance;
    purchaseEnabled: boolean;
    refundEnabled: boolean;
}

export interface AiCreditLedgerEntry {
    resourceId: string;
    type: string;
    amountCredits: string;
    description: string;
    modelResourceId: string | null;
    inputTokens: number | null;
    outputTokens: number | null;
    createdAt: string;
}

export interface AiCreditLedgerPage {
    entries: AiCreditLedgerEntry[];
    nextCursor: string | null;
}

export interface AiCreditOffer {
    resourceId: string;
    type: string;
    displayOrder: number;
    priceAmount: string;
    priceCurrency: string;
    baseCredits: string;
    validityDays: number | null;
    maximumPurchasesPerUser: number | null;
}

export interface AdminAiCreditPolicy {
    accountingMode: "DISABLED" | "OBSERVE" | "ENFORCED";
    purchaseEnabled: boolean;
    refundEnabled: boolean;
    manualGrantEnabled: boolean;
    scheduledTaskChargingEnabled: boolean;
    reservationExpirySeconds: number;
    lowBalanceCredits: string;
}

export interface AdminAiCreditStrategyJson {
    json: string;
}

export type AiCreditOfferType = "TOP_UP" | "SUBSCRIPTION";
export type AiCreditPromotionConditionType = "ALL_USERS" | "FIRST_PURCHASE" | "USER_ROLE" | "INVITATION_CODE";

export interface AiCreditStrategyMoney {
    amount: string;
    currency: string;
}

export interface AiCreditStrategyOffer {
    resourceId: string;
    type: AiCreditOfferType;
    enabled: boolean;
    displayOrder: number;
    price: AiCreditStrategyMoney;
    baseCreditsMicros: number;
    validityDays: number | null;
    maximumPurchasesPerUser: number | null;
}

export interface AiCreditPromotionCondition {
    type: AiCreditPromotionConditionType;
    value?: string | null;
}

export interface AiCreditPromotionBenefit {
    bonusMicros: number;
    discountBasisPoints: number;
}

export interface AiCreditStrategyPromotion {
    resourceId: string;
    enabled: boolean;
    priority: number;
    condition: AiCreditPromotionCondition;
    benefit: AiCreditPromotionBenefit;
    startsAt?: string | null;
    endsAt?: string | null;
}

export interface AiCreditStrategy {
    schemaVersion: number;
    enabled: boolean;
    offers: AiCreditStrategyOffer[];
    promotions: AiCreditStrategyPromotion[];
}
