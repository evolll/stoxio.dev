<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { AlertTriangle, ChevronDown, Sparkles } from "lucide-vue-next";
import { useChatStore } from "@/stores/chat";
import { Select, SelectContent, SelectItem, SelectTrigger } from "@/components/ui/select";

const chat = useChatStore();
const { locale, t } = useI18n();

const currentLabel = computed(() => {
    if (chat.modelUnavailable) {
        return t("model.unavailable");
    }
    return chat.selectedModel ? labelFor(chat.selectedModel.labels) : t("model.selectorLabel");
});

function labelFor(labels: Record<string, string>): string {
    return labels[locale.value] ?? labels.en ?? Object.values(labels)[0] ?? t("model.selectorLabel");
}

function selectProfile(value: unknown) {
    if (typeof value === "string") {
        chat.setModelResourceId(value);
    }
}
</script>

<template>
  <Select :model-value="chat.modelResourceId" @update:model-value="selectProfile">
    <SelectTrigger
      class="group h-full w-[5.5rem] min-w-0 gap-1 rounded-xl border-border/60 bg-background/80 px-1.5 py-1.5 text-left shadow-xl backdrop-blur-xl transition-[border-color,box-shadow,background-color] hover:border-primary/20 hover:bg-background/90 focus:border-primary/30 focus:ring-1 focus:ring-primary/20 sm:w-auto sm:min-w-[7.75rem] sm:gap-2 sm:px-2.5 [&>svg]:hidden"
      :aria-label="`${t('model.selectorLabel')}: ${currentLabel}`"
    >
      <span class="flex min-w-0 items-center gap-1 sm:gap-2">
        <span
          class="flex size-6 shrink-0 items-center justify-center rounded-md transition-colors"
          :class="
            chat.modelUnavailable
              ? 'bg-destructive/10 text-destructive'
              : 'bg-primary/10 text-primary group-hover:bg-primary/15'
          "
        >
          <AlertTriangle v-if="chat.modelUnavailable" class="size-3.5" />
          <Sparkles v-else class="size-3.5" />
        </span>
        <span class="hidden min-w-0 flex-col leading-none sm:flex">
          <span class="text-[9px] font-medium uppercase tracking-wide text-muted-foreground/70">
            {{ t("model.selectorLabel") }}
          </span>
          <span class="mt-0.5 truncate text-xs font-semibold text-foreground">{{ currentLabel }}</span>
        </span>
        <span class="max-w-8 truncate text-xs font-semibold text-foreground sm:hidden">{{ currentLabel }}</span>
        <ChevronDown
          class="ml-auto size-3.5 shrink-0 text-muted-foreground transition-transform group-data-[state=open]:rotate-180"
        />
      </span>
    </SelectTrigger>
    <SelectContent class="min-w-52">
      <SelectItem v-if="chat.modelUnavailable && chat.modelResourceId" :value="chat.modelResourceId" disabled>
        <span class="flex items-center gap-2 text-destructive">
          <AlertTriangle class="size-3.5" />
          <span class="text-sm font-medium">{{ t("model.unavailable") }}</span>
        </span>
      </SelectItem>
      <SelectItem v-for="profile in chat.models" :key="profile.resourceId" :value="profile.resourceId">
        <span class="flex min-w-0 items-center gap-2">
          <span class="flex size-7 items-center justify-center rounded-md bg-muted text-muted-foreground">
            <Sparkles class="size-3.5" />
          </span>
          <span class="flex min-w-0 flex-col">
            <span class="truncate text-sm font-medium text-foreground">{{ labelFor(profile.labels) }}</span>
          </span>
        </span>
      </SelectItem>
    </SelectContent>
  </Select>
</template>
