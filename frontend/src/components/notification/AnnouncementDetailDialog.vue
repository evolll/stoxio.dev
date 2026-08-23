<script setup lang="ts">
import { computed, type Component } from "vue";
import { useI18n } from "vue-i18n";
import { Info, TriangleAlert, Wrench } from "lucide-vue-next";
import type { AnnouncementType } from "@/lib/types";
import MarkdownText from "@/components/MarkdownText.vue";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";

const { t } = useI18n();

const props = withDefaults(
    defineProps<{
        open: boolean;
        type?: AnnouncementType | string;
        title?: string;
        content?: string;
    }>(),
    {
        type: "INFO",
        title: "",
        content: "",
    },
);

const emit = defineEmits<{
    "update:open": [value: boolean];
}>();

const icon = computed<Component>(() => {
    switch (props.type) {
        case "WARNING":
            return TriangleAlert;
        case "MAINTENANCE":
            return Wrench;
        default:
            return Info;
    }
});

const colorClass = computed(() => {
    switch (props.type) {
        case "WARNING":
            return "dialog-warning";
        case "MAINTENANCE":
            return "dialog-maintenance";
        default:
            return "dialog-info";
    }
});
</script>

<template>
  <Dialog :open="open" @update:open="emit('update:open', $event)">
    <DialogContent :class="colorClass">
      <DialogHeader>
        <DialogTitle class="flex items-center">
          <component :is="icon" class="mr-2 inline size-4" :style="{ color: 'var(--dialog-accent)' }" />
          <span :style="{ color: 'var(--dialog-accent)' }">{{ title }}</span>
        </DialogTitle>
      </DialogHeader>
      <MarkdownText v-if="content" :source="content" />
      <p v-else class="text-sm text-muted-foreground">
        {{ t("notification.banner.noContent") }}
      </p>
    </DialogContent>
  </Dialog>
</template>

<style scoped>
.dialog-info {
  --dialog-accent: var(--chart-2);
}
.dialog-warning {
  --dialog-accent: var(--chart-4);
}
.dialog-maintenance {
  --dialog-accent: var(--chart-5);
}

.dialog-info,
.dialog-warning,
.dialog-maintenance {
  border-left: 3px solid var(--dialog-accent);
}
</style>
