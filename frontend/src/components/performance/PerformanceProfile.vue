<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { MoveRight } from "lucide-vue-next";
import type { CSSProperties } from "vue";
import type { PerformanceSnapshot } from "@/lib/types";
import MetricHelpLabel from "@/components/metrics/MetricHelpLabel.vue";

interface ProfileBar {
    key: string;
    label: string;
    value: number;
    tone: "trend" | "risk" | "neutral";
}

const props = defineProps<{
    performance: PerformanceSnapshot;
    moneyWeightedReturn?: number | null;
}>();

const { t } = useI18n();

const bars = computed<ProfileBar[]>(() => {
    const values: ProfileBar[] = [];
    addBar(
        values,
        "annualizedReturn",
        t("analytics.annualizedReturn"),
        props.performance.annualizedReturn.value,
        "trend",
    );
    if (props.moneyWeightedReturn !== undefined) {
        addBar(values, "moneyWeightedReturn", t("analytics.moneyWeightedReturn"), props.moneyWeightedReturn, "trend");
    }
    addBar(values, "volatility", t("analytics.volatility"), props.performance.volatility.value, "neutral");
    addBar(
        values,
        "maximumDrawdown",
        t("analytics.maximumDrawdown"),
        props.performance.drawdown.maximumDrawdown.value,
        "risk",
    );
    return values;
});

const maximumMagnitude = computed(() => {
    return Math.max(...bars.value.map((bar) => Math.abs(bar.value)), 0.01);
});

const hasDrawdownPath = computed(() => {
    return props.performance.drawdown.peakDate != null && props.performance.drawdown.troughDate != null;
});

function addBar(values: ProfileBar[], key: string, label: string, value: number | null, tone: ProfileBar["tone"]) {
    if (value != null) {
        values.push({ key, label, value, tone });
    }
}

function barStyle(bar: ProfileBar): CSSProperties {
    const magnitude = Math.abs(bar.value) / maximumMagnitude.value;
    if (bar.tone !== "trend") {
        return { left: "0", width: `${Math.max(magnitude * 100, 2)}%` };
    }
    const width = Math.max(magnitude * 50, 1);
    return bar.value >= 0 ? { left: "50%", width: `${width}%` } : { right: "50%", width: `${width}%` };
}

function barClass(bar: ProfileBar): string {
    if (bar.tone === "risk") {
        return "bg-destructive/75";
    }
    if (bar.tone === "neutral") {
        return "bg-muted-foreground/55";
    }
    return bar.value >= 0 ? "bg-[var(--trend-up)]" : "bg-[var(--trend-down)]";
}

function formatPercentage(value: number): string {
    const percentage = value * 100;
    const sign = percentage > 0 ? "+" : "";
    return `${sign}${percentage.toFixed(2)}%`;
}
</script>

<template>
  <section v-if="bars.length" :aria-label="t('analytics.returnRiskProfile')">
    <div class="text-xs font-medium text-muted-foreground">
      <MetricHelpLabel
        :label="t('analytics.returnRiskProfile')"
        :description="t('analytics.descriptions.returnRiskProfile')"
      />
    </div>

    <div class="mt-3 grid gap-2.5">
      <div v-for="bar in bars" :key="bar.key" class="grid grid-cols-[8.5rem_minmax(0,1fr)_5rem] items-center gap-3">
        <span class="truncate text-xs text-muted-foreground">{{ bar.label }}</span>
        <div class="relative h-1.5 bg-muted/55">
          <span v-if="bar.tone === 'trend'" class="absolute inset-y-[-2px] left-1/2 w-px bg-border" />
          <div class="absolute inset-y-0" :class="barClass(bar)" :style="barStyle(bar)" />
        </div>
        <span class="text-right text-xs font-medium tabular-nums text-foreground">
          {{ formatPercentage(bar.value) }}
        </span>
      </div>
    </div>

    <div v-if="hasDrawdownPath" class="mt-4">
      <div class="mb-2 text-xs text-muted-foreground">{{ t("analytics.drawdownPath") }}</div>
      <div class="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)_auto_minmax(0,1fr)] items-start gap-2">
        <div>
          <div class="size-2 rounded-full bg-foreground" />
          <div class="mt-1 text-xs font-medium text-foreground">{{ t("analytics.peak") }}</div>
          <div class="text-xs tabular-nums text-muted-foreground">{{ performance.drawdown.peakDate }}</div>
        </div>
        <MoveRight class="mt-0.5 size-4 text-muted-foreground" />
        <div>
          <div class="size-2 rounded-full bg-destructive" />
          <div class="mt-1 text-xs font-medium text-foreground">{{ t("analytics.trough") }}</div>
          <div class="text-xs tabular-nums text-muted-foreground">{{ performance.drawdown.troughDate }}</div>
        </div>
        <MoveRight class="mt-0.5 size-4 text-muted-foreground" />
        <div>
          <div
            class="size-2 rounded-full"
            :class="performance.drawdown.recoveryDate ? 'bg-[var(--trend-up)]' : 'bg-muted-foreground'"
          />
          <div class="mt-1 text-xs font-medium text-foreground">
            {{ performance.drawdown.recoveryDate ? t("analytics.recovery") : t("analytics.unrecovered") }}
          </div>
          <div class="text-xs tabular-nums text-muted-foreground">
            {{ performance.drawdown.recoveryDate ?? performance.endDate ?? "--" }}
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
