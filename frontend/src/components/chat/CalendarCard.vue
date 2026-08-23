<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import type { DirectiveSnapshot } from "@/lib/types";
import { instrumentTypeKey, splitInstrumentId } from "@/lib/instrument";
import { temporalSnapshot } from "@/lib/directiveSnapshots";
import GainLossCalendar from "@/components/GainLossCalendar.vue";
import { Card, CardContent } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { useInstrumentCalendar } from "@/composables/useInstrumentCalendar";

const props = defineProps<{
    instrumentId: string;
    snapshot?: DirectiveSnapshot;
}>();

const emit = defineEmits<{ open: [instrumentId: string] }>();

const { t } = useI18n();
const split = computed(() => splitInstrumentId(props.instrumentId));
const { entries, load: loadCalendar } = useInstrumentCalendar(() => props.instrumentId);
const currency = computed(() => entries.value[0]?.currency);
const temporal = computed(() => temporalSnapshot(props.snapshot));

async function onNavigate({ start, end }: { start: string; end: string }) {
    await loadCalendar({ start, end }, "day");
}
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-2 py-3">
      <div class="flex items-center gap-2">
        <button class="text-base font-bold hover:underline" @click="emit('open', instrumentId)">
          {{ split.code }}
        </button>
        <Badge v-if="split.type" variant="outline" class="text-[10px]">
          {{ t(instrumentTypeKey(split.type)) }}
        </Badge>
        <span class="text-xs text-muted-foreground">{{ t("portfolio.calendar") }}</span>
      </div>
      <GainLossCalendar
        :entries="entries"
        :currency="currency"
        :initial-date="temporal?.asOfDate"
        :latest-date="temporal?.asOfDate"
        @navigate="onNavigate"
      />
    </CardContent>
  </Card>
</template>
