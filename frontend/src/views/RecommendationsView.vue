<script setup lang="ts">
import { RefreshCw } from "lucide-vue-next";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { useRecommendations } from "@/composables/useRecommendations";
import { useChatStore } from "@/stores/chat";
import type {
    AnalysisHorizon,
    RecommendationCandidate,
    RecommendationInstrumentType,
    RecommendationViewMode,
} from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import RecommendationToolbar from "@/components/recommendation/RecommendationToolbar.vue";
import RecommendationList from "@/components/recommendation/RecommendationList.vue";

const { t } = useI18n();
const router = useRouter();
const chat = useChatStore();
const {
    instrumentType,
    horizon,
    view,
    result,
    candidates,
    loading,
    error,
    selectInstrumentType,
    selectHorizon,
    selectView,
    reload,
} = useRecommendations();

function openCandidate(candidate: RecommendationCandidate) {
    router.push({ name: "instrument", params: { instrumentId: candidate.instrumentId } });
}

function askCandidate(candidate: RecommendationCandidate) {
    const reference = {
        ...(result.value?.view === "PERSONALIZED"
            ? { stateGeneration: result.value.stateGeneration }
            : { editionResourceId: result.value?.editionResourceId }),
        instrumentId: candidate.instrumentId,
        horizon: candidate.horizon,
    };
    chat.submit(
        t("recommendation.askPrompt", { name: candidate.instrumentName || candidate.instrumentId }),
        JSON.stringify({ recommendationReference: reference }),
    );
}

function handleInstrumentType(value: RecommendationInstrumentType) {
    selectInstrumentType(value);
}

function handleHorizon(value: AnalysisHorizon) {
    selectHorizon(value);
}

function handleView(value: RecommendationViewMode) {
    selectView(value);
}
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div class="mx-auto max-w-7xl">
        <header class="mb-5 flex items-end justify-between gap-4">
          <div>
            <h1 class="font-display text-2xl font-bold text-foreground">{{ t("recommendation.title") }}</h1>
            <div class="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
              <span>{{ t("recommendation.dataDate") }} {{ result?.dataDate ?? "--" }}</span>
            </div>
          </div>
          <Tooltip>
            <TooltipTrigger as-child>
              <Button variant="ghost" size="icon-sm" :disabled="loading" @click="reload">
                <RefreshCw class="size-4" :class="loading ? 'animate-spin' : ''" />
                <span class="sr-only">{{ t("common.refresh") }}</span>
              </Button>
            </TooltipTrigger>
            <TooltipContent>{{ t("common.refresh") }}</TooltipContent>
          </Tooltip>
        </header>

        <RecommendationToolbar
          :instrument-type="instrumentType"
          :horizon="horizon"
          :view="view"
          @select-instrument-type="handleInstrumentType"
          @select-horizon="handleHorizon"
          @select-view="handleView"
        />

        <p v-if="error" class="py-4 text-sm text-destructive">
          {{ t("recommendation.loadFailed") }}
        </p>

        <RecommendationList :candidates="candidates" :loading="loading" @open="openCandidate" @ask="askCandidate" />
      </div>
    </main>
  </div>
</template>
