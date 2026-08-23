import type { DirectiveSnapshot, TemporalDirectiveSnapshotData } from "@/lib/types";
import { dateRangeEndingAt, formatLocalDate, type DateRange } from "@/lib/dateRanges";

export function temporalSnapshot(snapshot: DirectiveSnapshot | undefined): TemporalDirectiveSnapshotData | null {
    const data = snapshot?.data;
    if (data?.mode !== "AS_OF") {
        return null;
    }
    return {
        ...data,
        asOfDate: localDateOfInstant(data.asOf) ?? data.asOfDate ?? dateOf(data.asOf),
    };
}

export function daysForPeriod(period: string, fallback = 30): number {
    switch ((period || "").toLowerCase()) {
        case "1w":
        case "week":
            return 7;
        case "1m":
        case "month":
            return 30;
        case "3m":
            return 90;
        case "6m":
            return 180;
        case "1y":
        case "year":
        case "all":
            return 365;
        default:
            return fallback;
    }
}

export function dateWindowEndingAt(endDate: string | undefined, days: number): DateRange {
    return dateRangeEndingAt(endDate, days);
}

function dateOf(value: string): string {
    if (value.length < DATE_LENGTH) {
        return value;
    }
    return value.slice(0, DATE_LENGTH);
}

function localDateOfInstant(value: string): string | null {
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
        return null;
    }
    return formatLocalDate(date);
}

const DATE_LENGTH = 10;
