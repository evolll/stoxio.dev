<script setup lang="ts">
import { computed, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { ArrowUpRight, ChevronDown, MessageSquareText } from "lucide-vue-next";
import type { RecommendationCandidate, PerformanceMetric } from "@/lib/types";
import { trendClass } from "@/lib/format";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";

const props = defineProps<{
    candidate: RecommendationCandidate;
}>();

const emit = defineEmits<{
    open: [candidate: RecommendationCandidate];
    ask: [candidate: RecommendationCandidate];
}>();

const { t } = useI18n();
const expanded = shallowRef(false);

const qualityVariant = computed(() => {
    if (props.candidate.quality.eligibility === "INELIGIBLE") {
        return "destructive" as const;
    }
    if (props.candidate.quality.eligibility === "COMPLETE") {
        return "default" as const;
    }
    return "secondary" as const;
});

function formatRatio(metric: PerformanceMetric): string {
    return metric.value == null ? "--" : metric.value.toFixed(2);
}

function formatMetricPercent(metric: PerformanceMetric): string {
    if (metric.value == null) {
        return "--";
    }
    return `${(metric.value * 100).toFixed(2)}%`;
}

function formatContribution(value: number | null): string {
    return value == null ? "--" : value.toFixed(2);
}

function formatSignedScore(value: number): string {
    const sign = value > 0 ? "+" : "";
    return `${sign}${value.toFixed(2)}`;
}

function formatNullablePercent(value: number | null): string {
    return value == null ? "--" : `${(value * 100).toFixed(2)}%`;
}

function formatCorrelation(value: number | null): string {
    return value == null ? "--" : value.toFixed(3);
}

function qualityReason(reason: string | null): string {
    return reason == null ? "" : t(`recommendation.qualityReason.${reason}`);
}
</script>

<template>
  <article class="relative rounded-md transition-colors hover:bg-muted/20">
    <div
      class="grid min-h-20 grid-cols-[2.5rem_minmax(0,1fr)_auto] items-center gap-3 px-2 py-3 sm:grid-cols-[3rem_minmax(12rem,1.5fr)_5rem_7rem_6rem_7rem_auto] sm:px-3"
    >
      <div class="text-center font-mono text-sm font-semibold tabular-nums text-muted-foreground">
        {{ candidate.rank }}
      </div>

      <div class="min-w-0">
        <div class="flex min-w-0 items-center gap-2">
          <button
            type="button"
            class="truncate text-left text-base font-medium text-foreground hover:underline"
            @click="emit('open', candidate)"
          >
            {{ candidate.instrumentName || candidate.instrumentId }}
          </button>
          <Badge
            v-if="candidate.category"
            variant="secondary"
            class="hidden max-w-32 truncate text-[10px] sm:inline-flex"
          >
            {{ candidate.category }}
          </Badge>
        </div>
        <div class="mt-1 truncate font-mono text-xs text-muted-foreground">{{ candidate.instrumentId }}</div>
      </div>

      <div class="hidden text-right sm:block">
        <div class="text-base font-semibold tabular-nums">{{ candidate.score.toFixed(1) }}</div>
        <div class="text-[10px] uppercase text-muted-foreground">{{ t("recommendation.score") }}</div>
        <div v-if="candidate.personalization" class="text-[10px] tabular-nums text-muted-foreground">
          {{ t("recommendation.baseScore", { score: candidate.personalization.baseScore.toFixed(1) }) }}
        </div>
      </div>

      <div class="hidden text-right sm:block">
        <div class="text-sm font-medium tabular-nums" :class="trendClass(candidate.performance.annualizedReturn.value)">
          {{ formatMetricPercent(candidate.performance.annualizedReturn) }}
        </div>
        <div class="text-[10px] uppercase text-muted-foreground">{{ t("recommendation.annualizedReturn") }}</div>
      </div>

      <div class="hidden text-right sm:block">
        <div class="text-sm font-medium tabular-nums">{{ formatRatio(candidate.performance.sharpeRatio) }}</div>
        <div class="text-[10px] uppercase text-muted-foreground">{{ t("recommendation.sharpe") }}</div>
      </div>

      <div class="hidden text-right sm:block">
        <div class="text-sm font-medium tabular-nums text-[var(--trend-down)]">
          {{ formatMetricPercent(candidate.performance.drawdown.maximumDrawdown) }}
        </div>
        <div class="text-[10px] uppercase text-muted-foreground">{{ t("recommendation.maxDrawdown") }}</div>
      </div>

      <div class="flex items-center justify-end gap-0.5">
        <Badge :variant="qualityVariant" class="mr-1 hidden text-[10px] lg:inline-flex">
          {{ t(`recommendation.eligibility.${candidate.quality.eligibility}`) }}
        </Badge>
        <Tooltip>
          <TooltipTrigger as-child>
            <Button variant="ghost" size="icon-sm" @click="emit('ask', candidate)">
              <MessageSquareText class="size-4" />
              <span class="sr-only">{{ t("recommendation.askAgent") }}</span>
            </Button>
          </TooltipTrigger>
          <TooltipContent>{{ t("recommendation.askAgent") }}</TooltipContent>
        </Tooltip>
        <Tooltip>
          <TooltipTrigger as-child>
            <Button variant="ghost" size="icon-sm" @click="emit('open', candidate)">
              <ArrowUpRight class="size-4" />
              <span class="sr-only">{{ t("recommendation.openInstrument") }}</span>
            </Button>
          </TooltipTrigger>
          <TooltipContent>{{ t("recommendation.openInstrument") }}</TooltipContent>
        </Tooltip>
        <Tooltip>
          <TooltipTrigger as-child>
            <Button variant="ghost" size="icon-sm" :aria-expanded="expanded" @click="expanded = !expanded">
              <ChevronDown class="size-4 transition-transform" :class="expanded ? 'rotate-180' : ''" />
              <span class="sr-only">{{ t("recommendation.details") }}</span>
            </Button>
          </TooltipTrigger>
          <TooltipContent>{{ t("recommendation.details") }}</TooltipContent>
        </Tooltip>
      </div>
    </div>

    <div v-if="expanded" class="grid gap-6 bg-muted/20 px-4 py-5 sm:grid-cols-2 lg:grid-cols-4">
      <section>
        <h3 class="text-xs font-semibold uppercase text-muted-foreground">{{ t("recommendation.performance") }}</h3>
        <dl class="mt-3 grid grid-cols-2 gap-x-4 gap-y-3">
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.totalReturn") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatMetricPercent(candidate.performance.totalReturn) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.volatility") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatMetricPercent(candidate.performance.volatility) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.sortino") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatRatio(candidate.performance.sortinoRatio) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.calmar") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatRatio(candidate.performance.calmarRatio) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.alpha") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatMetricPercent(candidate.performance.alpha) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.beta") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">{{ formatRatio(candidate.performance.beta) }}</dd>
          </div>
        </dl>
      </section>

      <section v-if="candidate.personalization">
        <h3 class="text-xs font-semibold uppercase text-muted-foreground">{{ t("recommendation.personalization") }}</h3>
        <dl class="mt-3 grid grid-cols-2 gap-x-4 gap-y-3">
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.baseRank") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">{{ candidate.personalization.baseRank }}</dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.riskAdjustment") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatSignedScore(candidate.personalization.riskAdjustment) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.diversificationAdjustment") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatSignedScore(candidate.personalization.diversificationAdjustment) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.marginalRiskAdjustment") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatSignedScore(candidate.personalization.marginalRiskAdjustment) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.positionExposure") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ (candidate.personalization.existingPositionWeight * 100).toFixed(1) }}%
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.categoryExposure") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ (candidate.personalization.categoryExposure * 100).toFixed(1) }}%
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.candidateCorrelation") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatCorrelation(candidate.personalization.candidateCorrelation) }}
            </dd>
          </div>
          <div>
            <dt class="text-xs text-muted-foreground">{{ t("recommendation.volatilityChange") }}</dt>
            <dd class="mt-0.5 text-sm font-medium tabular-nums">
              {{ formatNullablePercent(candidate.personalization.annualizedVolatilityChange) }}
            </dd>
          </div>
        </dl>
      </section>

      <section>
        <h3 class="text-xs font-semibold uppercase text-muted-foreground">{{ t("recommendation.factors") }}</h3>
        <div class="mt-3 space-y-2">
          <div
            v-for="factor in candidate.factors"
            :key="factor.name"
            class="grid grid-cols-[1fr_auto_auto] items-center gap-3 text-sm"
          >
            <span class="truncate text-muted-foreground">{{ t(`recommendation.factor.${factor.name}`) }}</span>
            <span class="font-mono text-xs tabular-nums">{{
              factor.normalizedScore == null ? "--" : factor.normalizedScore.toFixed(3)
            }}</span>
            <span class="w-12 text-right font-medium tabular-nums">{{ formatContribution(factor.contribution) }}</span>
          </div>
        </div>
      </section>

      <section class="sm:col-span-2 lg:col-span-1">
        <h3 class="text-xs font-semibold uppercase text-muted-foreground">{{ t("recommendation.dataQuality") }}</h3>
        <div class="mt-3 space-y-3">
          <div
            v-for="dimension in candidate.quality.dimensions"
            :key="dimension.name"
            class="flex items-start justify-between gap-3 text-sm"
          >
            <div class="min-w-0">
              <div class="truncate text-muted-foreground">{{ t(`recommendation.quality.${dimension.name}`) }}</div>
              <div v-if="dimension.reason" class="mt-0.5 text-xs leading-relaxed text-muted-foreground/80">
                {{ qualityReason(dimension.reason) }}
              </div>
              <div
                v-if="dimension.actualObservations != null && dimension.requiredObservations != null"
                class="mt-0.5 text-xs tabular-nums text-muted-foreground/80"
              >
                {{
                  t("recommendation.observationCoverage", {
                    actual: dimension.actualObservations,
                    required: dimension.requiredObservations,
                  })
                }}
              </div>
            </div>
            <span class="shrink-0 font-mono text-xs">{{ t(`recommendation.qualityStatus.${dimension.status}`) }}</span>
          </div>
        </div>
      </section>
    </div>
  </article>
</template>
