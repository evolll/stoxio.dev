<script setup lang="ts">
import { computed } from "vue";
import { Minus, Plus, RotateCcw } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import { Button } from "@/components/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

const props = withDefaults(
    defineProps<{
        zoom: number;
        minZoom?: number;
        maxZoom?: number;
    }>(),
    {
        minZoom: 1,
        maxZoom: 3,
    },
);

const emit = defineEmits<{
    zoomIn: [];
    zoomOut: [];
    reset: [];
}>();

const { t } = useI18n();
const zoomLabel = computed(() => `${Math.round(props.zoom * 100)}%`);
const canZoomIn = computed(() => props.zoom < props.maxZoom);
const canZoomOut = computed(() => props.zoom > props.minZoom);

function emitZoomIn() {
    if (canZoomIn.value) {
        emit("zoomIn");
    }
}

function emitZoomOut() {
    if (canZoomOut.value) {
        emit("zoomOut");
    }
}
</script>

<template>
  <div class="flex items-center gap-0.5">
    <Tooltip>
      <TooltipTrigger as-child>
        <Button
          variant="ghost"
          size="icon-sm"
          :aria-label="t('chat.zoomOut')"
          :title="t('chat.zoomOut')"
          :disabled="!canZoomOut"
          @click="emitZoomOut"
        >
          <Minus class="size-4" />
        </Button>
      </TooltipTrigger>
      <TooltipContent>{{ t("chat.zoomOut") }}</TooltipContent>
    </Tooltip>

    <span class="min-w-10 text-center text-[11px] tabular-nums text-muted-foreground">
      {{ zoomLabel }}
    </span>

    <Tooltip>
      <TooltipTrigger as-child>
        <Button
          variant="ghost"
          size="icon-sm"
          :aria-label="t('chat.zoomIn')"
          :title="t('chat.zoomIn')"
          :disabled="!canZoomIn"
          @click="emitZoomIn"
        >
          <Plus class="size-4" />
        </Button>
      </TooltipTrigger>
      <TooltipContent>{{ t("chat.zoomIn") }}</TooltipContent>
    </Tooltip>

    <Tooltip>
      <TooltipTrigger as-child>
        <Button
          variant="ghost"
          size="icon-sm"
          :aria-label="t('chat.resetZoom')"
          :title="t('chat.resetZoom')"
          @click="emit('reset')"
        >
          <RotateCcw class="size-3.5" />
        </Button>
      </TooltipTrigger>
      <TooltipContent>{{ t("chat.resetZoom") }}</TooltipContent>
    </Tooltip>
  </div>
</template>
