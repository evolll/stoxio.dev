<script setup lang="ts">
import { onMounted, onUnmounted, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import {
    ArrowUpDown,
    ChartNoAxesCombined,
    Check,
    Coins,
    Languages,
    Loader2,
    LogOut,
    Moon,
    Search,
    Settings,
    Sun,
    UserCog,
} from "lucide-vue-next";
import { usePrefsStore } from "@/stores/prefs";
import { useAuthStore } from "@/stores/auth";
import { userApi } from "@/lib/services";
import type { AppLocale } from "@/i18n";
import type { AcceptableValue } from "reka-ui";
import MarketMarquee from "@/components/MarketMarquee.vue";
import NotificationBell from "@/components/notification/NotificationBell.vue";
import { Button } from "@/components/ui/button";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuLabel,
    DropdownMenuRadioGroup,
    DropdownMenuRadioItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

const router = useRouter();
const { t } = useI18n();
const prefs = usePrefsStore();
const auth = useAuthStore();

const localeOptions: { value: AppLocale; label: string }[] = [
    { value: "en", label: "English" },
    { value: "zh-Hans", label: "简体中文" },
];

const CURRENCY_OPTIONS = ["USD", "CNY", "HKD", "EUR", "JPY", "GBP"];
const updatingCurrency = shallowRef(false);
const showDesktopMarquee = shallowRef(false);
const showMobileMarquee = shallowRef(false);

function updateMarqueeViewport() {
    showDesktopMarquee.value = window.matchMedia("(min-width: 768px)").matches;
    showMobileMarquee.value = !showDesktopMarquee.value;
}

onMounted(async () => {
    updateMarqueeViewport();
    window.addEventListener("resize", updateMarqueeViewport);
    try {
        const p = await userApi.getPreferences();
        if (p?.currency) {
            prefs.setDisplayCurrency(p.currency);
        }
    } catch {
        /* Non-fatal */
    }
});

onUnmounted(() => {
    window.removeEventListener("resize", updateMarqueeViewport);
});

async function changeCurrency(value: AcceptableValue) {
    const currency = typeof value === "string" ? value : "";
    if (!currency || currency === prefs.displayCurrency) {
        return;
    }
    updatingCurrency.value = true;
    const previous = prefs.displayCurrency;
    prefs.setDisplayCurrency(currency);
    try {
        const p = await userApi.updatePreferences({ currency });
        prefs.setDisplayCurrency(p.currency ?? currency);
    } catch {
        prefs.setDisplayCurrency(previous);
    } finally {
        updatingCurrency.value = false;
    }
}

function openSearch() {
    window.dispatchEvent(new Event("stoxio:open-search"));
}

function logout() {
    auth.logout();
    router.push({ name: "login" });
}
</script>

<template>
  <header
    class="flex h-14 shrink-0 items-center gap-2 border-b border-border/50 bg-background/80 px-3 backdrop-blur-sm sm:gap-3 sm:px-4"
  >
    <!-- Logo -->
    <RouterLink :to="{ name: 'agent' }" class="flex shrink-0 items-center gap-2">
      <img src="/logo-icon.svg" alt="Stoxio" class="size-7" />
      <span class="font-display text-base font-semibold tracking-tight">Stoxio</span>
    </RouterLink>

    <!-- Search trigger -->
    <button
      class="ml-1 flex size-10 items-center justify-center gap-2 rounded-lg border border-border/60 bg-muted/50 text-sm text-muted-foreground transition-colors hover:border-border hover:text-foreground sm:ml-4 sm:h-auto sm:w-auto sm:px-3 sm:py-1.5"
      :aria-label="t('market.searchPlaceholder')"
      @click="openSearch"
    >
      <Search class="size-3.5" />
      <span class="hidden sm:inline">{{ t("market.searchPlaceholder") }}</span>
      <kbd
        class="ml-2 hidden rounded border border-border bg-background px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground sm:inline"
        >⌘K</kbd
      >
    </button>

    <!-- Market marquee ticker -->
    <MarketMarquee v-if="showDesktopMarquee" class="mx-4 min-w-0 flex-1" />

    <!-- Right side: currency + extra slot + settings dropdown -->
    <div class="ml-auto flex shrink-0 items-center gap-0.5 sm:gap-1">
      <!-- Currency switcher -->
      <div class="hidden sm:block">
        <Select :model-value="prefs.displayCurrency" :disabled="updatingCurrency" @update:model-value="changeCurrency">
          <SelectTrigger class="h-8 w-20 border-border/60 text-xs" :aria-label="t('portfolio.displayCurrency')">
            <Loader2 v-if="updatingCurrency" class="size-3 animate-spin" />
            <SelectValue v-else />
          </SelectTrigger>
          <SelectContent>
            <SelectItem v-for="c in CURRENCY_OPTIONS" :key="c" :value="c">{{ c }}</SelectItem>
          </SelectContent>
        </Select>
      </div>

      <slot name="extra" />

      <Tooltip>
        <TooltipTrigger as-child>
          <Button
            variant="ghost"
            size="icon-sm"
            class="size-10 sm:size-8"
            :aria-label="t('nav.recommendations')"
            @click="router.push({ name: 'recommendations' })"
          >
            <ChartNoAxesCombined class="size-4" />
          </Button>
        </TooltipTrigger>
        <TooltipContent>{{ t("nav.recommendations") }}</TooltipContent>
      </Tooltip>

      <Tooltip>
        <TooltipTrigger as-child>
          <Button
            variant="ghost"
            size="icon-sm"
            class="size-10 sm:size-8"
            :aria-label="t('nav.credits')"
            @click="router.push({ name: 'credits' })"
          >
            <Coins class="size-4" />
          </Button>
        </TooltipTrigger>
        <TooltipContent>{{ t("nav.credits") }}</TooltipContent>
      </Tooltip>

      <!-- Notification bell + center -->
      <NotificationBell />

      <!-- Settings dropdown -->
      <DropdownMenu>
        <DropdownMenuTrigger as-child>
          <Button variant="ghost" size="icon-sm" class="size-10 sm:size-8" :aria-label="t('nav.settings')">
            <Settings class="size-4" />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end" class="w-48">
          <!-- Language -->
          <DropdownMenuLabel>{{ t("common.language") }}</DropdownMenuLabel>
          <DropdownMenuItem v-for="opt in localeOptions" :key="opt.value" @select="prefs.setLocale(opt.value)">
            <Check class="size-4" :class="prefs.locale === opt.value ? 'opacity-100' : 'opacity-0'" />
            <Languages class="size-4" />
            {{ opt.label }}
          </DropdownMenuItem>

          <DropdownMenuSeparator class="sm:hidden" />

          <DropdownMenuLabel class="sm:hidden">{{ t("portfolio.displayCurrency") }}</DropdownMenuLabel>
          <DropdownMenuRadioGroup
            class="sm:hidden"
            :model-value="prefs.displayCurrency"
            @update:model-value="changeCurrency"
          >
            <DropdownMenuRadioItem v-for="currency in CURRENCY_OPTIONS" :key="currency" :value="currency">
              {{ currency }}
            </DropdownMenuRadioItem>
          </DropdownMenuRadioGroup>

          <DropdownMenuSeparator />

          <!-- Trend style -->
          <DropdownMenuLabel>{{ t("common.theme") }}</DropdownMenuLabel>
          <DropdownMenuItem @select="prefs.toggleTrend()">
            <ArrowUpDown class="size-4" />
            {{ prefs.trendStyle === "red-up" ? t("common.trendRedUp") : t("common.trendGreenUp") }}
          </DropdownMenuItem>

          <!-- Theme toggle -->
          <DropdownMenuItem @select="prefs.toggleDark()">
            <Moon v-if="!prefs.darkMode" class="size-4" />
            <Sun v-else class="size-4" />
            {{ t("common.toggleTheme") }}
          </DropdownMenuItem>

          <DropdownMenuSeparator />

          <!-- Settings -->
          <DropdownMenuItem @select="router.push({ name: 'settings' })">
            <UserCog class="size-4" />
            {{ t("nav.settings") }}
          </DropdownMenuItem>

          <DropdownMenuItem @select="router.push({ name: 'credits' })">
            <Coins class="size-4" />
            {{ t("nav.credits") }}
          </DropdownMenuItem>

          <!-- Admin (conditional) -->
          <DropdownMenuItem v-if="auth.isAdmin" @select="router.push({ name: 'admin-overview' })">
            <Settings class="size-4" />
            {{ t("nav.admin") }}
          </DropdownMenuItem>

          <DropdownMenuSeparator />

          <!-- Logout -->
          <DropdownMenuItem @select="logout" variant="destructive">
            <LogOut class="size-4" />
            {{ t("nav.logout") }}
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    </div>
  </header>
  <MarketMarquee
    v-if="showMobileMarquee"
    class="border-b border-border/50 bg-background/80 px-3 md:hidden"
    :include-portfolio="false"
  />
</template>
