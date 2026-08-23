<script setup lang="ts">
// Admin overview: aggregate statistics plus quick entry points into the main backoffice modules.
import { onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import {
    Activity,
    Bot,
    Database,
    LineChart,
    Loader2,
    MessageSquare,
    Newspaper,
    Settings,
    Ticket,
    Users,
    Wallet,
} from "lucide-vue-next";
import { adminApi } from "@/lib/services";
import type { OverviewVo } from "@/lib/types";

const { t } = useI18n();

const overview = ref<OverviewVo | null>(null);
const loading = ref(false);
const error = ref("");

async function load() {
    loading.value = true;
    error.value = "";
    try {
        overview.value = await adminApi.overview();
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

const quickActions = [
    { name: "admin-users", labelKey: "admin.users", icon: Users },
    { name: "admin-invitation-codes", labelKey: "admin.invitationCodes", icon: Ticket },
    { name: "admin-conversations", labelKey: "admin.conversations", icon: MessageSquare },
    { name: "admin-models", labelKey: "admin.models", icon: Bot },
    { name: "admin-config", labelKey: "admin.config", icon: Settings },
    { name: "admin-data", labelKey: "admin.data", icon: Database },
    { name: "admin-source-health", labelKey: "admin.sourceHealth", icon: Activity },
] as const;

const statItems = [
    { key: "userCount", labelKey: "admin.counts.users", icon: Users },
    { key: "holdingCount", labelKey: "admin.counts.holdings", icon: Wallet },
    { key: "conversationCount", labelKey: "admin.counts.conversations", icon: MessageSquare },
    { key: "quoteCount", labelKey: "admin.counts.quotes", icon: LineChart },
    { key: "newsCount", labelKey: "admin.counts.news", icon: Newspaper },
] as const;

onMounted(load);
</script>

<template>
  <div class="space-y-6">
    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <template v-else>
      <section class="space-y-3">
        <div class="flex items-center justify-between gap-2">
          <h2 class="text-base font-semibold">{{ t("admin.quickActions") }}</h2>
          <span class="text-xs text-muted-foreground">{{ t("admin.quickActionsHint") }}</span>
        </div>
        <div class="grid gap-2 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
          <RouterLink
            v-for="action in quickActions"
            :key="action.name"
            :to="{ name: action.name }"
            class="row-hover flex items-center gap-3 rounded-md border border-border/60 px-3 py-3 text-sm font-medium"
          >
            <component :is="action.icon" class="size-4 text-muted-foreground" />
            <span>{{ t(action.labelKey) }}</span>
          </RouterLink>
        </div>
      </section>

      <section class="space-y-4 border-t border-border/60 pt-5">
        <h2 class="text-base font-semibold">{{ t("admin.overviewStats") }}</h2>
        <div class="grid gap-x-6 gap-y-4 sm:grid-cols-2 lg:grid-cols-3">
          <div
            v-for="c in statItems"
            :key="c.key"
            class="flex items-center justify-between border-l-2 border-primary/40 pl-3"
          >
            <div>
              <div class="text-sm text-muted-foreground">{{ t(c.labelKey) }}</div>
              <div class="mt-1 text-2xl font-semibold tabular-nums">
                {{ overview ? overview[c.key] : "--" }}
              </div>
            </div>
            <component :is="c.icon" class="size-6 text-muted-foreground" />
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
