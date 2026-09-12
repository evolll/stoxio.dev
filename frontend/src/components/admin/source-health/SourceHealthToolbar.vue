<script setup lang="ts">
import {computed} from "vue";
import {useI18n} from "vue-i18n";
import {Info, RefreshCw} from "lucide-vue-next";
import type {AdminChannelInfoVo} from "@/lib/types/admin";
import {Button} from "@/components/ui/button";
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from "@/components/ui/select";

const ALL_CHANNELS = "ALL";
const UNBOUND_CHANNEL = "UNBOUND";

const props = defineProps<{
  channels: AdminChannelInfoVo[];
  channelIds: string[];
  modelValue: string;
  selectedChannel: AdminChannelInfoVo | null;
  loading: boolean;
  totalCount: number;
  visibleCount: number;
}>();

const emit = defineEmits<{
  "update:modelValue": [value: string];
  refresh: [];
  "show-info": [channel: AdminChannelInfoVo];
}>();

const {t} = useI18n();

const channelOptions = computed(() => {
  const channelInfoById = new Map(props.channels.map((channel) => [channel.id, channel]));
  const channelIds = new Set([...props.channels.map((channel) => channel.id), ...props.channelIds]);
  return [...channelIds]
    .sort((left, right) => left.localeCompare(right))
    .map((id) => ({id, info: channelInfoById.get(id) ?? null}));
});

function channelLabel(channel: { id: string; info: AdminChannelInfoVo | null }): string {
  return channel.info?.direct ? `${t("admin.sourceHealthDirectChannel")} (${channel.id})` : channel.id;
}

function updateFilter(value: unknown) {
  if (typeof value === "string") {
    emit("update:modelValue", value);
  }
}
</script>

<template>
  <div class="flex flex-wrap items-center gap-3">
    <p class="min-w-0 flex-1 text-sm text-muted-foreground">
      {{ t("admin.sourceHealthHint") }}
    </p>

    <div class="flex w-full flex-wrap items-center gap-2 sm:w-auto">
      <Select :model-value="props.modelValue" @update:model-value="updateFilter">
        <SelectTrigger class="h-9 w-full sm:w-72" :aria-label="t('admin.sourceHealthChannelFilter')">
          <SelectValue :placeholder="t('admin.sourceHealthAllChannels')"/>
        </SelectTrigger>
        <SelectContent>
          <SelectItem :value="ALL_CHANNELS">{{ t("admin.sourceHealthAllChannels") }}</SelectItem>
          <SelectItem :value="UNBOUND_CHANNEL">{{ t("admin.sourceHealthUnboundChannel") }}</SelectItem>
          <SelectItem v-for="channel in channelOptions" :key="channel.id" :value="channel.id">
            {{ channelLabel(channel) }}
          </SelectItem>
        </SelectContent>
      </Select>

      <Button
        v-if="props.selectedChannel"
        variant="outline"
        size="sm"
        @click="emit('show-info', props.selectedChannel)"
      >
        <Info class="size-3.5"/>
        {{ t("admin.sourceHealthChannelInfo") }}
      </Button>
      <Button variant="outline" size="sm" :disabled="props.loading" @click="emit('refresh')">
        <RefreshCw class="size-4" :class="props.loading ? 'animate-spin' : ''"/>
        {{ t("common.refresh") }}
      </Button>
    </div>

    <span class="w-full text-xs tabular-nums text-muted-foreground sm:w-auto">
      {{ props.visibleCount }} / {{ props.totalCount }}
    </span>
  </div>
</template>
