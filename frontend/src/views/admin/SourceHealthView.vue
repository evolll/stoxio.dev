<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { Loader2, RefreshCw, RotateCcw, ShieldAlert } from "lucide-vue-next";
import { adminApi } from "@/lib/services/admin.service";
import type { AdminSourceHealthVo } from "@/lib/types/admin";
import { Button } from "@/components/ui/button";

const { t } = useI18n();
const items = ref<AdminSourceHealthVo[]>([]);
const loading = ref(false);
const pendingKeys = ref<Set<string>>(new Set());

onMounted(() => {
    load();
});

async function load() {
    loading.value = true;
    try {
        items.value = await adminApi.sourceHealth();
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("common.networkError"));
    } finally {
        loading.value = false;
    }
}

function keyOf(item: AdminSourceHealthVo): string {
    return `${item.scope}:${item.name}:${item.channelId ?? ""}`;
}

function stateClass(state: AdminSourceHealthVo["state"]): string {
    if (state === "ACTIVE") {
        return "text-emerald-600 dark:text-emerald-400";
    }
    if (state === "PROBING") {
        return "text-sky-600 dark:text-sky-400";
    }
    if (state === "DISABLED") {
        return "text-zinc-500 dark:text-zinc-400";
    }
    return "text-amber-600 dark:text-amber-400";
}

async function reset(item: AdminSourceHealthVo) {
    const key = keyOf(item);
    if (!item.channelId || pendingKeys.value.has(key)) {
        return;
    }
    pendingKeys.value.add(key);
    try {
        await adminApi.resetSourceHealth(item.scope, item.name, item.channelId);
        toast.success(t("admin.sourceHealthReset"));
        await load();
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("common.networkError"));
    } finally {
        pendingKeys.value.delete(key);
    }
}

async function unblock(item: AdminSourceHealthVo) {
    const key = keyOf(item);
    if (!item.channelId || pendingKeys.value.has(key)) {
        return;
    }
    pendingKeys.value.add(key);
    try {
        const accepted = await adminApi.unblockSourceHealth(item.scope, item.name, item.channelId);
        toast.success(accepted ? t("admin.sourceHealthUnblock") : t("admin.sourceHealthUnblockSkipped"));
        await load();
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("common.networkError"));
    } finally {
        pendingKeys.value.delete(key);
    }
}

function formatTime(value: string | null): string {
    if (!value) {
        return "-";
    }
    return new Date(value).toLocaleString();
}
</script>

<template>
  <div class="space-y-6">
    <div class="flex items-center justify-between">
      <p class="text-sm text-muted-foreground">{{ t("admin.sourceHealthHint") }}</p>
      <Button variant="outline" size="sm" :disabled="loading" @click="load()">
        <RefreshCw class="size-4" />
        {{ t("common.refresh") }}
      </Button>
    </div>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else-if="items.length === 0" class="border-y border-border/60 py-6 text-sm text-muted-foreground">
      {{ t("admin.sourceHealthEmpty") }}
    </div>

    <div v-else class="space-y-1">
      <div v-for="item in items" :key="keyOf(item)" class="border-b border-border/40 py-3 first:border-t">
        <div class="flex flex-wrap items-center gap-x-4 gap-y-2">
          <div class="min-w-0">
            <div class="flex items-center gap-2">
              <ShieldAlert class="size-4 shrink-0 text-muted-foreground" />
              <span class="truncate text-base font-medium">{{ item.name }}</span>
              <span class="text-xs text-muted-foreground">{{ item.scope }}</span>
            </div>
            <div class="mt-0.5 text-sm text-muted-foreground">
              {{ t("admin.sourceHealthChannel") }}: {{ item.channelId ?? "-" }}
            </div>
          </div>

          <div class="ml-auto flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
            <span class="font-medium tabular-nums" :class="stateClass(item.state)">{{ item.state }}</span>
            <span class="text-xs text-muted-foreground">
              {{ t("admin.sourceHealthFailures") }}: {{ item.consecutiveFailures }}
            </span>
            <span class="text-xs text-muted-foreground">
              {{ item.lastFailureKind ?? "-" }}
            </span>
            <span class="text-xs text-muted-foreground">
              {{ formatTime(item.suspendedUntil) }}
            </span>
          </div>

          <div class="flex gap-2">
            <Button
              variant="outline"
              size="sm"
              :disabled="!item.channelId || pendingKeys.has(keyOf(item))"
              @click="reset(item)"
            >
              <RotateCcw class="size-3.5" />
              {{ t("admin.sourceHealthReset") }}
            </Button>
            <Button
              variant="outline"
              size="sm"
              :disabled="!item.channelId || pendingKeys.has(keyOf(item))"
              @click="unblock(item)"
            >
              <ShieldAlert class="size-3.5" />
              {{ t("admin.sourceHealthUnblock") }}
            </Button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
