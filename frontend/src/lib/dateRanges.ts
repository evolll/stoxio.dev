export interface DateRange {
    start: string;
    end: string;
}

export function dateRangeEndingToday(days: number): DateRange {
    return dateRangeEndingAt(undefined, days);
}

export function dateRangeEndingAt(endDate: string | undefined, days: number): DateRange {
    const end = parseLocalDate(endDate) ?? today();
    const spanDays = Math.max(1, Math.floor(days));
    const start = new Date(end);
    start.setDate(start.getDate() - spanDays + 1);
    return toDateRange(start, end);
}

export function dateRangeEndingTodayByMonths(months: number): DateRange {
    const end = today();
    return toDateRange(subtractMonths(end, months), end);
}

export function dateRangeEndingTodayByYears(years: number): DateRange {
    return dateRangeEndingTodayByMonths(Math.max(1, Math.floor(years)) * 12);
}

export function formatLocalDate(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, "0");
    const day = String(date.getDate()).padStart(2, "0");
    return `${year}-${month}-${day}`;
}

function toDateRange(start: Date, end: Date): DateRange {
    if (start.getTime() <= end.getTime()) {
        return {
            start: formatLocalDate(start),
            end: formatLocalDate(end),
        };
    }
    return {
        start: formatLocalDate(end),
        end: formatLocalDate(start),
    };
}

function subtractMonths(date: Date, months: number): Date {
    const wholeMonths = Math.max(0, Math.floor(months));
    const target = new Date(date.getFullYear(), date.getMonth() - wholeMonths, 1);
    const lastDay = new Date(target.getFullYear(), target.getMonth() + 1, 0).getDate();
    target.setDate(Math.min(date.getDate(), lastDay));
    return target;
}

function parseLocalDate(value: string | undefined): Date | null {
    if (!value || value.length < DATE_LENGTH) {
        return null;
    }
    const parts = value.slice(0, DATE_LENGTH).split("-");
    if (parts.length !== 3) {
        return null;
    }
    const year = Number(parts[0]);
    const month = Number(parts[1]);
    const day = Number(parts[2]);
    if (!Number.isInteger(year) || !Number.isInteger(month) || !Number.isInteger(day)) {
        return null;
    }
    if (month < 1 || month > 12 || day < 1 || day > 31) {
        return null;
    }
    const date = new Date(year, month - 1, day);
    if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
        return null;
    }
    return date;
}

function today(): Date {
    const now = new Date();
    return new Date(now.getFullYear(), now.getMonth(), now.getDate());
}

const DATE_LENGTH = 10;
