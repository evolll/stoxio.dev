/**
 * Helpers for the canonical instrument id (TYPE.REGION.code form, e.g. "STOCK.CN.600519").
 * See the identifier vocabulary: `id` here is the full canonical id, `code` the bare market code.
 */

export interface SplitInstrumentId {
    type: string;
    region: string;
    code: string;
}

/**
 * Splits a canonical instrument id into its `type`, `region` and bare `code` on the first two dots.
 * Everything after the second dot is the code (so a code that itself contains a dot is preserved).
 * When the input has no dots (already a bare code), `type` and `region` are empty and `code` is the
 * whole input; a two-segment legacy value yields an empty `region`.
 */
export function splitInstrumentId(instrumentId: string): SplitInstrumentId {
    const first = instrumentId.indexOf(".");
    if (first < 0) {
        return { type: "", region: "", code: instrumentId };
    }
    const second = instrumentId.indexOf(".", first + 1);
    if (second < 0) {
        return { type: instrumentId.slice(0, first), region: "", code: instrumentId.slice(first + 1) };
    }
    return {
        type: instrumentId.slice(0, first),
        region: instrumentId.slice(first + 1, second),
        code: instrumentId.slice(second + 1),
    };
}

/**
 * Returns a usable display name while rejecting canonical ids accidentally persisted as names.
 */
export function instrumentNameOrCode(instrumentId: string, name?: string | null): string {
    const normalizedName = name?.trim();
    const code = splitInstrumentId(instrumentId).code;
    if (normalizedName && normalizedName !== instrumentId && normalizedName !== code) {
        return normalizedName;
    }
    return code || instrumentId;
}

export function instrumentTypeKey(type: string): string {
    return `instrument.type.${type || "UNKNOWN"}`;
}

export function instrumentRegionKey(region: string): string {
    return `instrument.region.${region || "UNKNOWN"}`;
}
