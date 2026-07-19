export type MacroRegion = 'CN' | 'US'

export type MacroIndicatorKey =
  | 'GDP'
  | 'CPI'
  | 'PPI'
  | 'PMI'
  | 'RETAIL_SALES'
  | 'INDUSTRIAL_PRODUCTION'
  | 'TRADE_BALANCE'
  | 'FX_RESERVES'
  | 'NEW_LOANS'
  | 'RESERVE_REQUIREMENT_RATIO'
  | 'M2'
  | 'INTEREST_RATE'
  | 'UNEMPLOYMENT'
  | 'PAYROLL_EMPLOYMENT'
  | 'INITIAL_UNEMPLOYMENT_CLAIMS'
  | 'CONSUMER_SENTIMENT'
  | 'TREASURY_3M'
  | 'TREASURY_1Y'
  | 'TREASURY_3Y'
  | 'TREASURY_10Y'

export interface MacroRegionOption {
  key: MacroRegion
  code: string
}

export interface MacroIndicatorOption {
  key: MacroIndicatorKey
  yield: boolean
}

export const MACRO_REGIONS: MacroRegionOption[] = [
  { key: 'CN', code: 'CN' },
  { key: 'US', code: 'US' },
]

export const MACRO_INDICATORS: MacroIndicatorOption[] = [
  { key: 'GDP', yield: false },
  { key: 'CPI', yield: false },
  { key: 'PPI', yield: false },
  { key: 'PMI', yield: false },
  { key: 'RETAIL_SALES', yield: false },
  { key: 'INDUSTRIAL_PRODUCTION', yield: false },
  { key: 'TRADE_BALANCE', yield: false },
  { key: 'FX_RESERVES', yield: false },
  { key: 'NEW_LOANS', yield: false },
  { key: 'RESERVE_REQUIREMENT_RATIO', yield: false },
  { key: 'M2', yield: false },
  { key: 'INTEREST_RATE', yield: false },
  { key: 'UNEMPLOYMENT', yield: false },
  { key: 'PAYROLL_EMPLOYMENT', yield: false },
  { key: 'INITIAL_UNEMPLOYMENT_CLAIMS', yield: false },
  { key: 'CONSUMER_SENTIMENT', yield: false },
  { key: 'TREASURY_3M', yield: true },
  { key: 'TREASURY_1Y', yield: true },
  { key: 'TREASURY_3Y', yield: true },
  { key: 'TREASURY_10Y', yield: true },
]

export const MACRO_YIELD_INDICATORS = MACRO_INDICATORS.filter((indicator) => indicator.yield)

export function isMacroIndicatorKey(value: string): value is MacroIndicatorKey {
  return MACRO_INDICATORS.some((indicator) => indicator.key === value)
}
