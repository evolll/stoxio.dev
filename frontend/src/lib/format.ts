import { usePrefsStore } from "@/stores/prefs";
import type { Money } from "@/lib/types/market";

function getDisplayCurrency(): string {
    return usePrefsStore().displayCurrency || "USD";
}

type MoneyLike = number | Money | null | undefined;

function resolveAmount(value: MoneyLike): number | null {
    if (value == null) {
        return null;
    }
    if (typeof value === "number") {
        return value;
    }
    if (typeof value === "object" && "amount" in value) {
        return value.amount;
    }
    return null;
}

function resolveCurrency(value: MoneyLike, fallback?: string): string {
    if (value != null && typeof value === "object" && "currency" in value) {
        return value.currency;
    }
    return fallback ?? getDisplayCurrency();
}

export function formatMoney(value: MoneyLike, currency?: string): string {
    const amount = resolveAmount(value);
    if (amount == null || Number.isNaN(amount)) {
        return "--";
    }
    const cur = currency ?? resolveCurrency(value);
    return new Intl.NumberFormat("en-US", {
        style: "currency",
        currency: cur,
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
    }).format(amount);
}

export function formatCompactMoney(value: MoneyLike, currency?: string): string {
    const amount = resolveAmount(value);
    if (amount == null || Number.isNaN(amount)) {
        return "--";
    }
    const c = currency ?? resolveCurrency(value);
    const abs = Math.abs(amount);
    if (abs >= 1_000_000_000) {
        return `${amount < 0 ? "-" : ""}${c} ${(abs / 1_000_000_000).toFixed(1)}B`;
    }
    if (abs >= 1_000_000) {
        return `${amount < 0 ? "-" : ""}${c} ${(abs / 1_000_000).toFixed(1)}M`;
    }
    if (abs >= 1_000) {
        return `${amount < 0 ? "-" : ""}${c} ${(abs / 1_000).toFixed(1)}K`;
    }
    return formatMoney(value, c);
}

export function formatNumber(value: number | null | undefined, digits = 2): string {
    if (value == null || Number.isNaN(value)) {
        return "--";
    }
    return new Intl.NumberFormat("en-US", {
        minimumFractionDigits: digits,
        maximumFractionDigits: digits,
    }).format(value);
}

export function formatPercent(value: number | null | undefined): string {
    if (value == null || Number.isNaN(value)) {
        return "--";
    }
    if (value === 0) {
        return "0%";
    }
    const sign = value > 0 ? "+" : "";
    return `${sign}${value.toFixed(2)}%`;
}

export function formatSignedMoney(value: MoneyLike, currency?: string): string {
    const amount = resolveAmount(value);
    if (amount == null || Number.isNaN(amount)) {
        return "--";
    }
    const sign = amount > 0 ? "+" : "";
    return `${sign}${formatMoney(value, currency)}`;
}

export function trendColor(delta: number | null | undefined): string {
    if (delta == null || delta === 0) {
        return "var(--muted-foreground)";
    }
    return delta > 0 ? "var(--trend-up)" : "var(--trend-down)";
}

export function trendClass(delta: number | { amount: number } | null | undefined): string {
    if (delta == null) {
        return "text-muted-foreground";
    }
    const n = typeof delta === "object" ? delta.amount : delta;
    if (n === 0) {
        return "text-muted-foreground";
    }
    return n > 0 ? "text-[var(--trend-up)]" : "text-[var(--trend-down)]";
}
