<script setup lang="ts">
import { Globe2 } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import type { MacroRegion, MacroRegionOption } from "@/lib/macro";

const props = defineProps<{
    regions: MacroRegionOption[];
    selectedRegion: MacroRegion;
}>();

const emit = defineEmits<{
    select: [region: MacroRegion];
}>();

const { t } = useI18n();
</script>

<template>
  <section class="rounded-lg bg-muted/30 px-4 py-4 sm:px-5">
    <div class="flex flex-wrap items-center justify-between gap-4">
      <div class="flex min-w-0 items-center gap-2">
        <Globe2 class="size-4 shrink-0 text-primary" />
        <span class="text-sm font-medium text-foreground">{{ t("macro.regionSelect") }}</span>
      </div>

      <div
        class="flex min-w-0 items-center gap-1 rounded-md bg-background/80 p-1"
        role="tablist"
        :aria-label="t('macro.regionSelect')"
      >
        <button
          v-for="region in props.regions"
          :key="region.key"
          type="button"
          role="tab"
          class="min-w-24 rounded px-3 py-1.5 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          :class="
            props.selectedRegion === region.key
              ? 'bg-primary text-primary-foreground'
              : 'text-muted-foreground hover:bg-accent hover:text-accent-foreground'
          "
          :aria-selected="props.selectedRegion === region.key"
          @click="emit('select', region.key)"
        >
          {{ t(`macro.regions.${region.key}`) }}
          <span class="ml-1 text-xs opacity-70">{{ region.code }}</span>
        </button>
      </div>
    </div>
  </section>
</template>
