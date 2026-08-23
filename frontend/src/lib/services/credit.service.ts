import { apiGet } from "../api";
import type { AiCreditLedgerPage, AiCreditOffer, AiCreditUserOverview } from "../types";

export const creditApi = {
    overview: () => apiGet<AiCreditUserOverview>("/user/credits"),
    ledger: (cursor?: string | null, limit = 25) =>
        apiGet<AiCreditLedgerPage>("/user/credits/ledger", { cursor, limit }),
    offers: () => apiGet<AiCreditOffer[]>("/user/credits/offers"),
};
