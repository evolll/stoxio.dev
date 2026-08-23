import type { MacroDataPoint } from "@/lib/types";
import { formatNumber } from "@/lib/format";

export type MacroRegion = "CN" | "US";

export type MacroIndicatorKey =
    | "GDP"
    | "CPI"
    | "PPI"
    | "PMI"
    | "RETAIL_SALES"
    | "INDUSTRIAL_PRODUCTION"
    | "TRADE_BALANCE"
    | "FX_RESERVES"
    | "NEW_LOANS"
    | "RESERVE_REQUIREMENT_RATIO"
    | "M2"
    | "INTEREST_RATE"
    | "UNEMPLOYMENT"
    | "PAYROLL_EMPLOYMENT"
    | "INITIAL_UNEMPLOYMENT_CLAIMS"
    | "CONSUMER_SENTIMENT"
    | "TREASURY_3M"
    | "TREASURY_1Y"
    | "TREASURY_3Y"
    | "TREASURY_10Y";

export interface MacroRegionOption {
    key: MacroRegion;
    code: string;
}

export interface MacroIndicatorOption {
    key: MacroIndicatorKey;
    yield: boolean;
    regions: readonly MacroRegion[];
}

export interface MacroDisplayPoint extends MacroDataPoint {
    unit: string | null;
}

export const MACRO_REGIONS: MacroRegionOption[] = [
    { key: "CN", code: "CN" },
    { key: "US", code: "US" },
];

export const MACRO_INDICATORS: MacroIndicatorOption[] = [
    { key: "GDP", yield: false, regions: ["CN", "US"] },
    { key: "CPI", yield: false, regions: ["CN", "US"] },
    { key: "PPI", yield: false, regions: ["CN", "US"] },
    { key: "PMI", yield: false, regions: ["CN", "US"] },
    { key: "RETAIL_SALES", yield: false, regions: ["CN", "US"] },
    { key: "INDUSTRIAL_PRODUCTION", yield: false, regions: ["CN", "US"] },
    { key: "TRADE_BALANCE", yield: false, regions: ["CN", "US"] },
    { key: "FX_RESERVES", yield: false, regions: ["CN"] },
    { key: "NEW_LOANS", yield: false, regions: ["CN"] },
    { key: "RESERVE_REQUIREMENT_RATIO", yield: false, regions: ["CN"] },
    { key: "M2", yield: false, regions: ["CN", "US"] },
    { key: "INTEREST_RATE", yield: false, regions: ["CN", "US"] },
    { key: "UNEMPLOYMENT", yield: false, regions: ["CN", "US"] },
    { key: "PAYROLL_EMPLOYMENT", yield: false, regions: ["US"] },
    { key: "INITIAL_UNEMPLOYMENT_CLAIMS", yield: false, regions: ["US"] },
    { key: "CONSUMER_SENTIMENT", yield: false, regions: ["US"] },
    { key: "TREASURY_3M", yield: true, regions: ["CN", "US"] },
    { key: "TREASURY_1Y", yield: true, regions: ["CN", "US"] },
    { key: "TREASURY_3Y", yield: true, regions: ["CN", "US"] },
    { key: "TREASURY_10Y", yield: true, regions: ["CN", "US"] },
];

export const MACRO_YIELD_INDICATORS = MACRO_INDICATORS.filter((indicator) => indicator.yield);

export function macroIndicatorsForRegion(region: MacroRegion): MacroIndicatorOption[] {
    return MACRO_INDICATORS.filter((indicator) => indicator.regions.includes(region));
}

export function isMacroIndicatorKey(value: string): value is MacroIndicatorKey {
    return MACRO_INDICATORS.some((indicator) => indicator.key === value);
}

export function presentMacroPoint(point: MacroDataPoint): MacroDisplayPoint {
    const presentation = displayValue(point);
    return {
        ...point,
        value: presentation.value,
        unit: presentation.unit,
    };
}

export function formatMacroValue(point: MacroDataPoint | null | undefined, digits = 2): string {
    if (!point) {
        return "--";
    }
    const displayed = presentMacroPoint(point);
    const value = formatNumber(displayed.value, digits);
    return displayed.unit ? `${value} ${displayed.unit}` : value;
}

export interface MacroPeriodPresentation {
    translationKey: string;
    parameters: Record<string, number>;
}

export function presentMacroPeriod(point: MacroDataPoint): MacroPeriodPresentation | null {
    if (point.indicator !== "GDP") {
        return null;
    }
    const year = Number(point.date.slice(0, 4));
    const month = Number(point.date.slice(5, 7));
    if (!Number.isInteger(year) || !Number.isInteger(month)) {
        return null;
    }
    if (point.period === String(year)) {
        return periodPresentation("macro.periods.annual", year);
    }
    if (point.region === "CN") {
        return chinaGdpPeriod(year, month);
    }
    if (point.region === "US" && [1, 4, 7, 10].includes(month)) {
        return periodPresentation("macro.periods.quarter", year, (month - 1) / 3 + 1);
    }
    return null;
}

function chinaGdpPeriod(year: number, month: number): MacroPeriodPresentation | null {
    if (month === 3) {
        return periodPresentation("macro.periods.quarterToDate", year, 1);
    }
    if (month === 6) {
        return periodPresentation("macro.periods.halfYear", year);
    }
    if (month === 9) {
        return periodPresentation("macro.periods.firstThreeQuarters", year);
    }
    if (month === 12) {
        return periodPresentation("macro.periods.annual", year);
    }
    return null;
}

function periodPresentation(translationKey: string, year: number, quarter?: number): MacroPeriodPresentation {
    return {
        translationKey,
        parameters: quarter == null ? { year } : { year, quarter },
    };
}

interface DisplayValue {
    value: number;
    unit: string | null;
}

function displayValue(point: MacroDataPoint): DisplayValue {
    if (isCnyAmount(point)) {
        return { value: point.value / 1_000_000_000_000, unit: "万亿元" };
    }
    if (isUsdAmount(point)) {
        return { value: point.value / 100_000_000, unit: "亿美元" };
    }
    if (isCount(point)) {
        return { value: point.value / 10_000, unit: "万人" };
    }
    if (isPercentage(point)) {
        return { value: point.value, unit: "%" };
    }
    if (isIndex(point)) {
        return { value: point.value, unit: "index" };
    }
    return { value: point.value, unit: null };
}

function isCnyAmount(point: MacroDataPoint): boolean {
    return (
        point.region === "CN" &&
        (point.indicator === "GDP" || point.indicator === "M2" || point.indicator === "NEW_LOANS")
    );
}

function isUsdAmount(point: MacroDataPoint): boolean {
    return (
        point.indicator === "TRADE_BALANCE" ||
        point.indicator === "FX_RESERVES" ||
        (point.region === "US" && (point.indicator === "GDP" || point.indicator === "M2"))
    );
}

function isCount(point: MacroDataPoint): boolean {
    return point.indicator === "PAYROLL_EMPLOYMENT" || point.indicator === "INITIAL_UNEMPLOYMENT_CLAIMS";
}

function isPercentage(point: MacroDataPoint): boolean {
    if (point.indicator === "CPI" || point.indicator === "PPI") {
        return true;
    }
    return (
        point.indicator === "RETAIL_SALES" ||
        point.indicator === "INDUSTRIAL_PRODUCTION" ||
        point.indicator === "RESERVE_REQUIREMENT_RATIO" ||
        point.indicator === "INTEREST_RATE" ||
        point.indicator === "UNEMPLOYMENT" ||
        point.indicator === "TREASURY_3M" ||
        point.indicator === "TREASURY_1Y" ||
        point.indicator === "TREASURY_3Y" ||
        point.indicator === "TREASURY_10Y"
    );
}

function isIndex(point: MacroDataPoint): boolean {
    return (
        point.indicator === "CPI" ||
        point.indicator === "PPI" ||
        point.indicator === "PMI" ||
        point.indicator === "CONSUMER_SENTIMENT"
    );
}
