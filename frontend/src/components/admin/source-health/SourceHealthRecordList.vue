<script setup lang="ts">
import {useI18n} from "vue-i18n";
import {Info, Loader2, RotateCcw, ShieldAlert} from "lucide-vue-next";
import type {AdminChannelInfoVo, AdminSourceHealthVo} from "@/lib/types/admin";
import {Button} from "@/components/ui/button";

const props = defineProps<{
  items: AdminSourceHealthVo[];
  pendingKeys: ReadonlySet<string>;
  channelInfoById: Readonly<Record<string, AdminChannelInfoVo>>;
  emptyText: string;
}>();

const emit = defineEmits<{
  reset: [item: AdminSourceHealthVo];
  unblock: [item: AdminSourceHealthVo];
  "show-info": [channel: AdminChannelInfoVo];
}>();

const {t} = useI18n();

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

function formatTime(value: string | null): string {
  if (!value) {
    return "-";
  }
  return new Date(value).toLocaleString();
}

function channelInfoFor(item: AdminSourceHealthVo): AdminChannelInfoVo | null {
  return item.channelId ? (props.channelInfoById[item.channelId] ?? null) : null;
}

function showChannelInfo(item: AdminSourceHealthVo) {
  const channel = channelInfoFor(item);
  if (channel) {
    emit("show-info", channel);
  }
}
</script>

<template>
  <div v-if="props.items.length === 0" class="border-y border-border/60 py-6 text-sm text-muted-foreground">
    {{ props.emptyText }}
  </div>

  <div v-else class="space-y-1">
    <div v-for="item in props.items" :key="keyOf(item)" class="border-b border-border/40 py-3 first:border-t">
      <div class="flex flex-wrap items-center gap-x-4 gap-y-2">
        <div class="min-w-0">
          <div class="flex items-center gap-2">
            <ShieldAlert class="size-4 shrink-0 text-muted-foreground"/>
            <span class="truncate text-base font-medium">{{ item.name }}</span>
            <span class="text-xs text-muted-foreground">{{ item.scope }}</span>
          </div>
          <div class="mt-0.5 flex items-center gap-1 text-sm text-muted-foreground">
            <span>{{ t("admin.sourceHealthChannel") }}:</span>
            <Button
              v-if="channelInfoFor(item)"
              variant="ghost"
              size="sm"
              class="h-7 min-w-0 max-w-full px-1.5 font-mono text-xs"
              @click="showChannelInfo(item)"
            >
              <Info class="size-3 shrink-0"/>
              <span class="truncate">{{ item.channelId }}</span>
            </Button>
            <span v-else class="font-mono text-xs">
              {{ item.channelId ?? t("admin.sourceHealthUnboundChannel") }}
            </span>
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
            :disabled="!item.channelId || props.pendingKeys.has(keyOf(item))"
            @click="emit('reset', item)"
          >
            <Loader2 v-if="props.pendingKeys.has(keyOf(item))" class="size-3.5 animate-spin"/>
            <RotateCcw v-else class="size-3.5"/>
            {{ t("admin.sourceHealthReset") }}
          </Button>
          <Button
            variant="outline"
            size="sm"
            :disabled="!item.channelId || props.pendingKeys.has(keyOf(item))"
            @click="emit('unblock', item)"
          >
            <ShieldAlert class="size-3.5"/>
            {{ t("admin.sourceHealthUnblock") }}
          </Button>
        </div>
      </div>
    </div>
  </div>
</template>
