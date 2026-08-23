<script setup lang="ts">
import { Loader2 } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import type { RecommendationCandidate } from "@/lib/types";
import RecommendationRow from "@/components/recommendation/RecommendationRow.vue";

defineProps<{
    candidates: RecommendationCandidate[];
    loading: boolean;
}>();

const emit = defineEmits<{
    open: [candidate: RecommendationCandidate];
    ask: [candidate: RecommendationCandidate];
}>();

const { t } = useI18n();
</script>

<template>
  <div class="min-h-64">
    <div v-if="loading" class="flex min-h-64 items-center justify-center">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>
    <div v-else-if="candidates.length" class="space-y-1">
      <RecommendationRow
        v-for="candidate in candidates"
        :key="`${candidate.instrumentId}:${candidate.horizon}`"
        :candidate="candidate"
        @open="emit('open', $event)"
        @ask="emit('ask', $event)"
      />
    </div>
    <div v-else class="flex min-h-64 items-center justify-center text-sm text-muted-foreground">
      {{ t("recommendation.empty") }}
    </div>
  </div>
</template>
