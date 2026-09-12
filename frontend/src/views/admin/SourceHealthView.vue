<script setup lang="ts">
import {computed, onMounted, ref, shallowRef, watch} from "vue";
import {useI18n} from "vue-i18n";
import {toast} from "vue-sonner";
import ChannelInfoDialog from "@/components/admin/source-health/ChannelInfoDialog.vue";
import SourceHealthRecordList from "@/components/admin/source-health/SourceHealthRecordList.vue";
import SourceHealthToolbar from "@/components/admin/source-health/SourceHealthToolbar.vue";
import {Loader2} from "lucide-vue-next";
import {adminApi} from "@/lib/services/admin.service";
import type {AdminChannelInfoVo, AdminSourceHealthVo} from "@/lib/types/admin";

const ALL_CHANNELS = "ALL";
const UNBOUND_CHANNEL = "UNBOUND";

const { t } = useI18n();
const items = ref<AdminSourceHealthVo[]>([]);
const channels = ref<AdminChannelInfoVo[]>([]);
const loading = shallowRef(false);
const pendingKeys = ref<Set<string>>(new Set());
const channelFilter = shallowRef(ALL_CHANNELS);
const activeChannel = shallowRef<AdminChannelInfoVo | null>(null);

const channelIds = computed(() => {
  const ids = new Set(channels.value.map((channel) => channel.id));
  for (const item of items.value) {
    if (item.channelId) {
      ids.add(item.channelId);
    }
  }
  return [...ids];
});

const channelInfoById = computed(() => {
  const result: Record<string, AdminChannelInfoVo> = {};
  for (const channel of channels.value) {
    result[channel.id] = channel;
  }
  return result;
});

const selectedChannel = computed(() => {
  if (channelFilter.value === ALL_CHANNELS || channelFilter.value === UNBOUND_CHANNEL) {
    return null;
  }
  return channelInfoById.value[channelFilter.value] ?? null;
});

const filteredItems = computed(() => {
  if (channelFilter.value === ALL_CHANNELS) {
    return items.value;
  }
  if (channelFilter.value === UNBOUND_CHANNEL) {
    return items.value.filter((item) => item.channelId === null);
  }
  return items.value.filter((item) => item.channelId === channelFilter.value);
});

watch(channelIds, (ids) => {
  if (
    channelFilter.value !== ALL_CHANNELS &&
    channelFilter.value !== UNBOUND_CHANNEL &&
    !ids.includes(channelFilter.value)
  ) {
    channelFilter.value = ALL_CHANNELS;
  }
});

async function load() {
    loading.value = true;
  const [healthResult, channelResult] = await Promise.allSettled([adminApi.sourceHealth(), adminApi.channels()]);
  if (healthResult.status === "fulfilled") {
    items.value = healthResult.value ?? [];
  } else {
    toast.error(healthResult.reason instanceof Error ? healthResult.reason.message : t("common.networkError"));
  }
  if (channelResult.status === "fulfilled") {
    channels.value = channelResult.value ?? [];
  } else {
    toast.error(channelResult.reason instanceof Error ? channelResult.reason.message : t("common.networkError"));
  }
  loading.value = false;
}

function keyOf(item: AdminSourceHealthVo): string {
    return `${item.scope}:${item.name}:${item.channelId ?? ""}`;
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

function showChannelInfo(channel: AdminChannelInfoVo) {
  activeChannel.value = channel;
}

function closeChannelInfo() {
  activeChannel.value = null;
}

onMounted(load);
</script>

<template>
  <div class="space-y-6">
    <SourceHealthToolbar
      :channels="channels"
      :channel-ids="channelIds"
      :model-value="channelFilter"
      :selected-channel="selectedChannel"
      :loading="loading"
      :total-count="items.length"
      :visible-count="filteredItems.length"
      @update:model-value="channelFilter = $event"
      @refresh="load"
      @show-info="showChannelInfo"
    />

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <SourceHealthRecordList
      v-else
      :items="filteredItems"
      :pending-keys="pendingKeys"
      :channel-info-by-id="channelInfoById"
      :empty-text="channelFilter === ALL_CHANNELS ? t('admin.sourceHealthEmpty') : t('admin.sourceHealthFilteredEmpty')"
      @reset="reset"
      @unblock="unblock"
      @show-info="showChannelInfo"
    />

    <ChannelInfoDialog :channel="activeChannel" @close="closeChannelInfo"/>
  </div>
</template>
