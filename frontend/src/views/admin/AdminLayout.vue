<script setup lang="ts">
// Admin backoffice shell: sidebar-based navigation, separate from the main app.
import { computed, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { RouterLink, RouterView, useRoute, useRouter } from "vue-router";
import {
    Activity,
    ArrowLeft,
    ArrowUpDown,
    Bot,
    Check,
    Coins,
    Database,
    FileText,
    Languages,
    LayoutGrid,
    ListChecks,
    LogOut,
    Menu,
    Megaphone,
    MessageSquare,
    Moon,
    Settings,
    Shield,
    Sun,
    Ticket,
    UserCog,
    Users,
    X,
} from "lucide-vue-next";
import { usePrefsStore } from "@/stores/prefs";
import { useAuthStore } from "@/stores/auth";
import type { AppLocale } from "@/i18n";
import { Button } from "@/components/ui/button";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuLabel,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const prefs = usePrefsStore();
const auth = useAuthStore();
const mobileNavigationOpen = shallowRef(false);

const navSections = [
    {
        labelKey: "admin.sectionOverview",
        items: [{ name: "admin-overview", labelKey: "admin.overview", icon: LayoutGrid }],
    },
    {
        labelKey: "admin.sectionOperations",
        items: [
            { name: "admin-users", labelKey: "admin.users", icon: Users },
            { name: "admin-invitation-codes", labelKey: "admin.invitationCodes", icon: Ticket },
            { name: "admin-announcements", labelKey: "admin.announcements", icon: Megaphone },
            { name: "admin-conversations", labelKey: "admin.conversations", icon: MessageSquare },
            { name: "admin-models", labelKey: "admin.models", icon: Bot },
        ],
    },
    {
        labelKey: "admin.sectionSystem",
        items: [
            { name: "admin-config", labelKey: "admin.config", icon: Settings },
            { name: "admin-source-health", labelKey: "admin.sourceHealth", icon: Activity },
            { name: "admin-jobs", labelKey: "admin.jobs.title", icon: ListChecks },
            { name: "admin-data", labelKey: "admin.data", icon: Database },
        ],
    },
    {
        labelKey: "admin.sectionCommercial",
        items: [
            { name: "admin-credits", labelKey: "admin.credit.title", icon: Coins },
            { name: "admin-legal-documents", labelKey: "admin.legal.title", icon: FileText },
        ],
    },
];

const allNavItems = computed(() => navSections.flatMap((section) => section.items));

const detailTitleKeys: Record<string, string> = {
    "admin-user-detail": "admin.userDetailTitle",
    "admin-user-conversations": "admin.userConversationsTitle",
    "admin-user-holdings": "admin.userHoldingsTitle",
    "admin-user-watchlist": "admin.userWatchlistTitle",
    "admin-user-memory": "admin.userMemoryTitle",
    "admin-user-preferences": "admin.userPreferencesTitle",
};

const pageTitle = computed(() => {
    const current = allNavItems.value.find((item) => item.name === route.name);
    if (current) {
        return t(current.labelKey);
    }
    const detailKey = detailTitleKeys[String(route.name)];
    return detailKey ? t(detailKey) : t("admin.title");
});

const localeOptions: { value: AppLocale; label: string }[] = [
    { value: "en", label: "English" },
    { value: "zh-Hans", label: "简体中文" },
];

function logout() {
    auth.logout();
    router.push({ name: "login" });
}
</script>

<template>
  <div class="flex min-h-dvh bg-background text-foreground">
    <!-- Sidebar -->
    <aside class="sticky top-0 hidden h-dvh w-56 shrink-0 flex-col border-r border-border/50 bg-sidebar md:flex">
      <!-- Sidebar header -->
      <div class="flex h-14 items-center gap-2 border-b border-border/50 px-4">
        <div class="flex size-7 items-center justify-center rounded-lg bg-primary text-primary-foreground">
          <Shield class="size-4" />
        </div>
        <span class="font-semibold tracking-tight">{{ t("admin.title") }}</span>
      </div>

      <!-- Nav items -->
      <nav class="min-h-0 flex-1 overflow-y-auto p-2">
        <section v-for="section in navSections" :key="section.labelKey" class="mt-2 first:mt-0">
          <p class="px-3 pb-1 pt-2 text-[10px] font-medium uppercase tracking-wider text-sidebar-foreground/40">
            {{ t(section.labelKey) }}
          </p>
          <RouterLink
            v-for="item in section.items"
            :key="item.name"
            :to="{ name: item.name }"
            class="flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
            active-class="bg-sidebar-accent text-sidebar-accent-foreground"
          >
            <component :is="item.icon" class="size-4" />
            <span>{{ t(item.labelKey) }}</span>
          </RouterLink>
        </section>
      </nav>

      <!-- Sidebar footer -->
      <div class="border-t border-border/50 p-2 space-y-1">
        <RouterLink
          :to="{ name: 'agent' }"
          class="flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
        >
          <ArrowLeft class="size-4" />
          <span>{{ t("admin.backToApp") }}</span>
        </RouterLink>
      </div>
    </aside>

    <!-- Main content area -->
    <div class="flex min-w-0 flex-1 flex-col">
      <!-- Top bar -->
      <header
        class="sticky top-0 z-20 flex h-14 items-center justify-between border-b border-border/50 bg-background/80 px-4 backdrop-blur-sm sm:px-6"
      >
        <div class="flex min-w-0 items-center gap-2">
          <Button
            variant="ghost"
            size="icon"
            class="size-10 md:hidden"
            :aria-label="t('admin.title')"
            @click="mobileNavigationOpen = true"
          >
            <Menu class="size-5" />
          </Button>
          <h1 class="truncate text-lg font-semibold tracking-tight">
            {{ pageTitle }}
          </h1>
        </div>
        <div class="flex items-center gap-1">
          <DropdownMenu>
            <DropdownMenuTrigger as-child>
              <Button variant="ghost" size="icon-sm" class="size-10 sm:size-8" :aria-label="t('nav.settings')">
                <Settings class="size-4" />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" class="w-48">
              <DropdownMenuLabel>{{ t("common.language") }}</DropdownMenuLabel>
              <DropdownMenuItem v-for="opt in localeOptions" :key="opt.value" @select="prefs.setLocale(opt.value)">
                <Check class="size-4" :class="prefs.locale === opt.value ? 'opacity-100' : 'opacity-0'" />
                <Languages class="size-4" />
                {{ opt.label }}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuLabel>{{ t("common.theme") }}</DropdownMenuLabel>
              <DropdownMenuItem @select="prefs.toggleTrend()">
                <ArrowUpDown class="size-4" />
                {{ prefs.trendStyle === "red-up" ? t("common.trendRedUp") : t("common.trendGreenUp") }}
              </DropdownMenuItem>
              <DropdownMenuItem @select="prefs.toggleDark()">
                <Moon v-if="!prefs.darkMode" class="size-4" />
                <Sun v-else class="size-4" />
                {{ t("common.toggleTheme") }}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuItem @select="router.push({ name: 'settings' })">
                <UserCog class="size-4" />
                {{ t("nav.settings") }}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuItem @select="logout" variant="destructive">
                <LogOut class="size-4" />
                {{ t("nav.logout") }}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </header>

      <!-- Page content -->
      <main class="min-w-0 flex-1 p-4 sm:p-6">
        <RouterView />
      </main>
    </div>
  </div>

  <Teleport to="body">
    <Transition name="admin-navigation">
      <div
        v-if="mobileNavigationOpen"
        class="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm md:hidden"
        @click="mobileNavigationOpen = false"
      />
    </Transition>
    <Transition name="admin-navigation-drawer">
      <aside
        v-if="mobileNavigationOpen"
        class="fixed inset-y-0 left-0 z-50 flex w-[min(86vw,20rem)] flex-col border-r border-border/50 bg-sidebar md:hidden"
      >
        <div class="flex h-14 shrink-0 items-center justify-between gap-2 border-b border-border/50 px-3">
          <div class="flex min-w-0 items-center gap-2">
            <div class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary text-primary-foreground">
              <Shield class="size-4" />
            </div>
            <span class="truncate font-semibold tracking-tight">{{ t("admin.title") }}</span>
          </div>
          <button
            type="button"
            class="hover-surface flex size-10 shrink-0 items-center justify-center rounded-md text-muted-foreground transition-colors"
            :aria-label="t('common.close')"
            :title="t('common.close')"
            @click="mobileNavigationOpen = false"
          >
            <X class="size-4" />
          </button>
        </div>

        <nav class="min-h-0 flex-1 overflow-y-auto p-2">
          <section v-for="section in navSections" :key="section.labelKey" class="mt-2 first:mt-0">
            <p class="px-3 pb-1 pt-2 text-[10px] font-medium uppercase tracking-wider text-sidebar-foreground/40">
              {{ t(section.labelKey) }}
            </p>
            <RouterLink
              v-for="item in section.items"
              :key="item.name"
              :to="{ name: item.name }"
              class="flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
              active-class="bg-sidebar-accent text-sidebar-accent-foreground"
              @click="mobileNavigationOpen = false"
            >
              <component :is="item.icon" class="size-4" />
              <span>{{ t(item.labelKey) }}</span>
            </RouterLink>
          </section>
        </nav>

        <div class="border-t border-border/50 p-2">
          <RouterLink
            :to="{ name: 'agent' }"
            class="flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
            @click="mobileNavigationOpen = false"
          >
            <ArrowLeft class="size-4" />
            <span>{{ t("admin.backToApp") }}</span>
          </RouterLink>
        </div>
      </aside>
    </Transition>
  </Teleport>
</template>

<style scoped>
.admin-navigation-enter-active,
.admin-navigation-leave-active {
  transition: opacity 0.15s ease;
}

.admin-navigation-enter-from,
.admin-navigation-leave-to {
  opacity: 0;
}

.admin-navigation-drawer-enter-active,
.admin-navigation-drawer-leave-active {
  transition:
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1),
    transform 0.25s cubic-bezier(0.4, 0, 0.2, 1);
}

.admin-navigation-drawer-enter-from,
.admin-navigation-drawer-leave-to {
  opacity: 0;
  transform: translateX(-16px);
}
</style>
