import { createI18n } from "vue-i18n";
import en from "./locales/en";
import zhHans from "./locales/zh-Hans";

export type AppLocale = "en" | "zh-Hans";

export const APP_LOCALES: AppLocale[] = ["en", "zh-Hans"];

export const LOCALE_KEY = "stoxio_locale";

const SUPPORTED: AppLocale[] = APP_LOCALES;

// Resolve the initial locale: persisted choice first, else navigator language.
function resolveLocale(): AppLocale {
    const stored = localStorage.getItem(LOCALE_KEY);
    if (stored && SUPPORTED.includes(stored as AppLocale)) {
        return stored as AppLocale;
    }
    const nav = (navigator.language || "en").toLowerCase();
    return nav.startsWith("zh") ? "zh-Hans" : "en";
}

const i18n = createI18n({
    legacy: false,
    globalInjection: true,
    locale: resolveLocale(),
    fallbackLocale: "en",
    messages: {
        en,
        "zh-Hans": zhHans,
    },
});

export default i18n;
