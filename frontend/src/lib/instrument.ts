/**
 * Helpers for the canonical instrument id (TYPE.code form, e.g. "STOCK_CN.600519").
 * See the identifier vocabulary: `id` here is the full canonical id, `code` the bare market code.
 */

export interface SplitInstrumentId {
  type: string
  code: string
}

/**
 * Splits a canonical instrument id into its `type` and bare `code` on the first dot. When the input
 * has no dot (already a bare code), `type` is empty and `code` is the whole input.
 */
export function splitInstrumentId(instrumentId: string): SplitInstrumentId {
  const dot = instrumentId.indexOf('.')
  if (dot < 0) {
    return { type: '', code: instrumentId }
  }
  return { type: instrumentId.slice(0, dot), code: instrumentId.slice(dot + 1) }
}
