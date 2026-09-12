<script setup lang="ts">
import {useI18n} from "vue-i18n";
import type {AdminChannelInfoVo} from "@/lib/types/admin";
import {Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle} from "@/components/ui/dialog";

const props = defineProps<{
  channel: AdminChannelInfoVo | null;
}>();

const emit = defineEmits<{
  close: [];
}>();

const {t} = useI18n();

function handleOpenChange(open: boolean) {
  if (!open) {
    emit("close");
  }
}

function valueOrDash(value: string | number | null): string {
  return value === null ? "-" : String(value);
}
</script>

<template>
  <Dialog :open="props.channel !== null" @update:open="handleOpenChange">
    <DialogContent class="max-w-md">
      <DialogHeader>
        <DialogTitle>{{ t("admin.sourceHealthChannelInfoTitle") }}</DialogTitle>
        <DialogDescription v-if="props.channel" class="break-all font-mono">
          {{ props.channel.id }}
        </DialogDescription>
      </DialogHeader>

      <div v-if="props.channel" class="space-y-3 text-sm">
        <div class="grid grid-cols-[minmax(7rem,auto)_1fr] gap-x-4 gap-y-2">
          <span class="text-muted-foreground">{{ t("admin.sourceHealthChannelType") }}</span>
          <span>{{
              props.channel.direct ? t("admin.sourceHealthDirectChannel") : t("admin.sourceHealthProxyChannel")
            }}</span>

          <template v-if="!props.channel.direct">
            <span class="text-muted-foreground">{{ t("admin.sourceHealthChannelScheme") }}</span>
            <span>{{ valueOrDash(props.channel.scheme) }}</span>
            <span class="text-muted-foreground">{{ t("admin.sourceHealthChannelHost") }}</span>
            <span class="break-all font-mono">{{ valueOrDash(props.channel.host) }}</span>
            <span class="text-muted-foreground">{{ t("admin.sourceHealthChannelPort") }}</span>
            <span class="tabular-nums">{{ valueOrDash(props.channel.port) }}</span>
          </template>

          <span class="text-muted-foreground">{{ t("admin.sourceHealthChannelCredentials") }}</span>
          <span>
            {{
              props.channel.hasCredentials
                ? t("admin.sourceHealthChannelCredentialsConfigured")
                : t("admin.sourceHealthChannelCredentialsNotConfigured")
            }}
          </span>
        </div>
        <p class="text-sm text-muted-foreground">{{ t("admin.sourceHealthChannelCredentialsHint") }}</p>
      </div>
    </DialogContent>
  </Dialog>
</template>
