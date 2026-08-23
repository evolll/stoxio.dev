import { defineStore } from "pinia";
import { ref, watch } from "vue";
import i18n, { type AppLocale, LOCALE_KEY } from "@/i18n";
import { clearApiCache } from "@/lib/api";

export type TrendStyle = "red-up" | "green-up";

const DARK_KEY = "stoxio_dark";
const TREND_KEY = "stoxio_trend";
const CURRENCY_KEY = "stoxio_currency";

// Apply preferences to the <html> element.
function applyDark(dark: boolean) {
    document.documentElement.classList.toggle("dark", dark);
}

function applyTrend(style: TrendStyle) {
    // Default red-up needs no attribute; green-up sets the override.
    if (style === "green-up") {
        document.documentElement.setAttribute("data-trend", "green-up");
    } else {
        document.documentElement.removeAttribute("data-trend");
    }
}

export const usePrefsStore = defineStore("prefs", () => {
    const darkMode = ref<boolean>(localStorage.getItem(DARK_KEY) === "1");
    const trendStyle = ref<TrendStyle>((localStorage.getItem(TREND_KEY) as TrendStyle) || "red-up");
    // Mirror i18n's resolved locale (persistence handled in i18n bootstrap).
    const locale = ref<AppLocale>(i18n.global.locale.value as AppLocale);
    // Display currency for money formatting across the app.
    const displayCurrency = ref<string>(localStorage.getItem(CURRENCY_KEY) || "USD");

    function init() {
        applyDark(darkMode.value);
        applyTrend(trendStyle.value);
        // Keep i18n and persisted storage aligned on startup.
        i18n.global.locale.value = locale.value;
    }

    function toggleDark() {
        darkMode.value = !darkMode.value;
    }

    function toggleTrend() {
        trendStyle.value = trendStyle.value === "red-up" ? "green-up" : "red-up";
    }

    function setLocale(l: AppLocale) {
        locale.value = l;
        i18n.global.locale.value = l;
        localStorage.setItem(LOCALE_KEY, l);
    }

    function setDisplayCurrency(c: string) {
        if (c === displayCurrency.value) {
            return;
        }
        displayCurrency.value = c;
        localStorage.setItem(CURRENCY_KEY, c);
        // Portfolio endpoints carry no currency param (the server converts by user
        // preference), so their cached results would be stale after a switch. Drop
        // the cache so the components' currency watchers re-fetch fresh amounts.
        clearApiCache();
    }

    watch(darkMode, (v) => {
        localStorage.setItem(DARK_KEY, v ? "1" : "0");
        applyDark(v);
    });

    watch(trendStyle, (v) => {
        localStorage.setItem(TREND_KEY, v);
        applyTrend(v);
    });

    return {
        darkMode,
        trendStyle,
        locale,
        displayCurrency,
        init,
        toggleDark,
        toggleTrend,
        setLocale,
        setDisplayCurrency,
    };
});
