<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import type { AiCreditBalance } from "@/lib/types";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

const props = defineProps<{
    balance: AiCreditBalance | null;
    loading?: boolean;
}>();

const { t } = useI18n();

const available = computed(() => Number(props.balance?.availableCredits ?? 0));
const reserved = computed(() => Number(props.balance?.reservedCredits ?? 0));
const refundable = computed(() => Number(props.balance?.refundableCredits ?? 0));
const total = computed(() => available.value + reserved.value + refundable.value);
const percent = computed(() => (total.value > 0 ? Math.round((available.value / total.value) * 100) : 0));
const tooltip = computed(() => {
    if (props.loading) {
        return t("common.loading");
    }
    if (!props.balance) {
        return t("credits.title");
    }
    return [
        `${t("credits.available")} ${available.value}`,
        `${t("credits.reserved")} ${reserved.value}`,
        `${t("credits.refundable")} ${refundable.value}`,
    ].join(" · ");
});
</script>

<template>
  <Tooltip>
    <TooltipTrigger as-child>
      <div
        class="w-full cursor-default"
        role="progressbar"
        :aria-valuemin="0"
        :aria-valuemax="100"
        :aria-valuenow="percent"
        :aria-label="tooltip"
      >
        <div class="flex items-center justify-between gap-2 text-[11px]">
          <span class="text-muted-foreground">{{ t("credits.title") }}</span>
          <span class="tabular-nums font-medium text-foreground">{{ available }}</span>
        </div>
        <div class="mt-1 h-1.5 w-full overflow-hidden rounded-full bg-primary/20">
          <span
            class="block h-full rounded-full bg-primary transition-all duration-300"
            :style="{ width: `${percent}%` }"
          />
        </div>
      </div>
    </TooltipTrigger>
    <TooltipContent>
      {{ tooltip }}
    </TooltipContent>
  </Tooltip>
</template>
