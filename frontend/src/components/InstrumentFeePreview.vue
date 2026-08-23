<script setup lang="ts">
import { computed, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { ChevronDown } from "lucide-vue-next";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Slider } from "@/components/ui/slider";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { formatMoney, formatNumber } from "@/lib/format";
import type {
    AnnualRateFeeRule,
    ByAmountFeeRule,
    ByHoldingDaysFeeRule,
    FixedFeeRule,
    InstrumentFeeRule,
    InstrumentFeeSchedule,
    InstrumentFeeType,
    InstrumentTradeConstraints,
    Money,
} from "@/lib/types";

type FeeZoneKey = "buy" | "hold" | "sell";
type FeeTone = "blue" | "cyan" | "red" | "purple" | "green" | "emerald" | "amber" | "primary" | "muted";
type ZoneState = "normal" | "warning" | "closed" | "unknown";
type StatusTone = "open" | "warning" | "closed" | "unknown";

interface ZoneLayout {
    key: FeeZoneKey;
    left: number;
    width: number;
}

interface FeePreviewLine {
    key: string;
    zone: FeeZoneKey;
    ruleIndex: number;
    rule: InstrumentFeeRule;
    amount: number;
    name: string;
    value: string;
    range: string;
    bounds: string;
    tone: FeeTone;
}

interface FeeZoneSummary {
    key: FeeZoneKey;
    label: string;
    caption: string;
    total: number;
    lines: FeePreviewLine[];
    notice: string | null;
    state: ZoneState;
}

interface StatusItem {
    key: "buy" | "sell";
    label: string;
    value: string;
    tone: StatusTone;
    notice: string | null;
}

interface SummaryItem {
    key: string;
    label: string;
    value: string;
    caption: string;
    disabled: boolean;
}

interface FeeDetailRow {
    key: string;
    group: string;
    name: string;
    range: string;
    bounds: string;
    value: string;
    estimate: string;
    current: boolean;
    previewed: boolean;
}

const props = defineProps<{
    schedule: InstrumentFeeSchedule;
    constraints?: InstrumentTradeConstraints | null;
    fallbackCurrency?: string;
}>();

const { t } = useI18n();

const MIN_AMOUNT = 1;
const MAX_AMOUNT = 100_000_000;
const DEFAULT_AMOUNT = 100_000;
const MIN_AMOUNT_LOG = Math.log10(MIN_AMOUNT);
const MAX_AMOUNT_LOG = Math.log10(MAX_AMOUNT);
const MIN_DAYS = 0;
const MAX_DAYS = 3650;
const DEFAULT_DAYS = 365;
const DAYS_PER_YEAR = 365;

const amountInput = shallowRef(String(DEFAULT_AMOUNT));
const holdingDaysInput = shallowRef(String(DEFAULT_DAYS));
const detailsOpen = shallowRef(false);

const currency = computed(() => props.schedule.currency || constraintCurrency.value || props.fallbackCurrency || "USD");

const constraintCurrency = computed(() => {
    const constraints = props.constraints;
    if (constraints == null) {
        return null;
    }
    if ("minBuyAmount" in constraints && constraints.minBuyAmount) {
        return constraints.minBuyAmount.currency;
    }
    if ("maxBuyAmount" in constraints && constraints.maxBuyAmount) {
        return constraints.maxBuyAmount.currency;
    }
    if ("buyStepAmount" in constraints && constraints.buyStepAmount) {
        return constraints.buyStepAmount.currency;
    }
    return null;
});

const amount = computed(() => normalizeNumber(amountInput.value, MIN_AMOUNT, MAX_AMOUNT, DEFAULT_AMOUNT));
const holdingDays = computed(() =>
    Math.round(normalizeNumber(holdingDaysInput.value, MIN_DAYS, MAX_DAYS, DEFAULT_DAYS)),
);
const amountLog = computed(() => Math.log10(Math.max(amount.value, MIN_AMOUNT)));
const amountMoney = computed<Money>(() => ({ amount: amount.value, currency: currency.value }));
const amountSliderValue = computed<number[]>({
    get: () => [amountLog.value],
    set: (values) => {
        const value = firstSliderValue(values, amountLog.value);
        setAmount(10 ** value);
    },
});
const holdingDaysSliderValue = computed<number[]>({
    get: () => [holdingDays.value],
    set: (values) => {
        setHoldingDays(firstSliderValue(values, holdingDays.value));
    },
});

const previewLines = computed(() => selectedPreviewLines());
const previewedRuleKeys = computed(() => new Set(previewLines.value.map((line) => ruleKey(line.rule, line.ruleIndex))));

const zones = computed<FeeZoneSummary[]>(() => {
    return zoneLayouts.map((layout) => {
        const lines = previewLines.value.filter((line) => line.zone === layout.key);
        return {
            key: layout.key,
            label: zoneLabel(layout.key),
            caption: zoneCaption(layout.key),
            total: sum(lines.map((line) => line.amount)),
            lines,
            notice: zoneNotice(layout.key),
            state: zoneState(layout.key),
        };
    });
});

const summaryTotal = computed(() => sum(zones.value.map((zone) => zone.total)));
const totalPercent = computed(() => {
    if (amount.value <= 0) {
        return null;
    }
    return (summaryTotal.value / amount.value) * 100;
});
const statusItems = computed<StatusItem[]>(() => [
    {
        key: "buy",
        label: t("instrument.profile.buy"),
        value: buyStatusText(),
        tone: buyStatusTone(),
        notice: zoneNotice("buy"),
    },
    {
        key: "sell",
        label: t("instrument.profile.sell"),
        value: sellStatusText(),
        tone: sellStatusTone(),
        notice: zoneNotice("sell"),
    },
]);
const summaryItems = computed<SummaryItem[]>(() => [
    ...zones.value.map((zone) => ({
        key: zone.key,
        label: zone.label,
        value: moneyText(zone.total),
        caption: zone.caption,
        disabled: zone.state !== "normal",
    })),
    {
        key: "total",
        label: t("instrument.profile.totalFees"),
        value: moneyText(summaryTotal.value),
        caption: t("instrument.profile.principalPercent", {
            value: totalPercent.value == null ? "--" : `${formatNumber(totalPercent.value, 3)}%`,
        }),
        disabled: false,
    },
]);

const detailRows = computed<FeeDetailRow[]>(() => {
    return props.schedule.rules.map((rule, index) => {
        const zonesForRule = previewZones(rule.type);
        const key = ruleKey(rule, index);
        return {
            key,
            group: zonesForRule.length ? zonesForRule.map(zoneLabel).join(" / ") : t("instrument.profile.otherFees"),
            name: feeRuleTitle(rule),
            range: feeRuleRange(rule),
            bounds: feeRuleBounds(rule),
            value: feeRuleValue(rule),
            estimate: estimateText(rule),
            current: previewedRuleKeys.value.has(key),
            previewed: zonesForRule.length > 0,
        };
    });
});

function selectedPreviewLines(): FeePreviewLine[] {
    const lines: FeePreviewLine[] = [];
    const matched = new Set<string>();
    props.schedule.rules.forEach((rule, index) => {
        for (const zone of previewZones(rule.type)) {
            const matchKey = `${zone}:${rule.type}`;
            if (matched.has(matchKey)) {
                continue;
            }
            const estimated = estimate(rule);
            if (estimated == null) {
                continue;
            }
            matched.add(matchKey);
            lines.push({
                key: `${zone}-${index}-${rule.type}`,
                zone,
                ruleIndex: index,
                rule,
                amount: estimated,
                name: feeRuleTitle(rule),
                value: feeRuleValue(rule),
                range: feeRuleRange(rule),
                bounds: feeRuleBounds(rule),
                tone: feeTone(rule.type),
            });
        }
    });
    return lines;
}

function estimate(rule: InstrumentFeeRule): number | null {
    if (rule.kind === "BY_AMOUNT") {
        return estimateByAmount(rule as ByAmountFeeRule);
    }
    if (rule.kind === "BY_HOLDING_DAYS") {
        return estimateByHoldingDays(rule as ByHoldingDaysFeeRule);
    }
    if (rule.kind === "FIXED") {
        return estimateFixed(rule as FixedFeeRule);
    }
    if (rule.kind === "ANNUAL_RATE") {
        return estimateAnnual(rule as AnnualRateFeeRule);
    }
    return null;
}

function estimateByAmount(rule: ByAmountFeeRule): number | null {
    if (!matchesAmount(rule)) {
        return null;
    }
    return clampFeeAmount(amount.value * rule.rate, rule);
}

function estimateByHoldingDays(rule: ByHoldingDaysFeeRule): number | null {
    if (!matchesHoldingDays(rule)) {
        return null;
    }
    return amount.value * rule.rate;
}

function estimateFixed(rule: FixedFeeRule): number | null {
    if (rule.fixedAmount.currency !== currency.value) {
        return null;
    }
    return rule.fixedAmount.amount;
}

function estimateAnnual(rule: AnnualRateFeeRule): number {
    return (amount.value * rule.rate * holdingDays.value) / DAYS_PER_YEAR;
}

function matchesAmount(rule: ByAmountFeeRule): boolean {
    if (rule.minApplicableAmount && !matchesMinimumAmount(rule.minApplicableAmount)) {
        return false;
    }
    if (rule.maxApplicableAmount && !matchesMaximumAmount(rule.maxApplicableAmount)) {
        return false;
    }
    return true;
}

function matchesMinimumAmount(minimum: Money): boolean {
    return minimum.currency === currency.value && amount.value >= minimum.amount;
}

function matchesMaximumAmount(maximum: Money): boolean {
    return maximum.currency === currency.value && amount.value < maximum.amount;
}

function matchesHoldingDays(rule: ByHoldingDaysFeeRule): boolean {
    if (rule.minHoldingDays != null && holdingDays.value < rule.minHoldingDays) {
        return false;
    }
    if (rule.maxHoldingDays != null && holdingDays.value >= rule.maxHoldingDays) {
        return false;
    }
    return true;
}

function clampFeeAmount(value: number, rule: ByAmountFeeRule): number {
    let result = value;
    if (rule.minFeeAmount && rule.minFeeAmount.currency === currency.value && result < rule.minFeeAmount.amount) {
        result = rule.minFeeAmount.amount;
    }
    if (rule.maxFeeAmount && rule.maxFeeAmount.currency === currency.value && result > rule.maxFeeAmount.amount) {
        result = rule.maxFeeAmount.amount;
    }
    return result;
}

function estimateText(rule: InstrumentFeeRule): string {
    const zonesForRule = previewZones(rule.type);
    if (zonesForRule.length === 0) {
        return t("instrument.profile.notPreviewed");
    }
    const line = previewLines.value.find((item) => item.rule === rule);
    if (!line) {
        return t("instrument.profile.notMatched");
    }
    if (zonesForRule.length > 1) {
        return t("instrument.profile.eachSideFee", { value: moneyText(line.amount) });
    }
    return moneyText(line.amount);
}

function previewZones(type: InstrumentFeeType): FeeZoneKey[] {
    if (type === "SUBSCRIPTION_FEE") {
        return ["buy"];
    }
    if (type === "MANAGEMENT_FEE" || type === "CUSTODY_FEE" || type === "SALES_SERVICE_FEE") {
        return ["hold"];
    }
    if (type === "REDEMPTION_FEE" || type === "STAMP_DUTY") {
        return ["sell"];
    }
    if (type === "COMMISSION" || type === "TRANSFER_FEE" || type === "PLATFORM_FEE") {
        return ["buy", "sell"];
    }
    return [];
}

function zoneNotice(zone: FeeZoneKey): string | null {
    const constraints = props.constraints;
    if (zone === "buy") {
        if (constraints?.kind === "CLOSED" || constraints?.kind === "BUY_CLOSED") {
            return t("instrument.profile.buyClosed");
        }
        if (constraints?.kind === "LARGE_LIMITED" && exceedsMaxBuy(constraints)) {
            return t("instrument.profile.overMaxBuy");
        }
    }
    if (zone === "sell" && isSellClosed(constraints)) {
        return t("instrument.profile.sellClosed");
    }
    return null;
}

function zoneState(zone: FeeZoneKey): ZoneState {
    const constraints = props.constraints;
    if (zone === "buy") {
        if (constraints?.kind === "UNKNOWN") {
            return "unknown";
        }
        if (constraints?.kind === "CLOSED" || constraints?.kind === "BUY_CLOSED") {
            return "closed";
        }
        if (constraints?.kind === "LARGE_LIMITED" && exceedsMaxBuy(constraints)) {
            return "warning";
        }
    }
    if (zone === "sell") {
        if (constraints?.kind === "UNKNOWN") {
            return "unknown";
        }
        if (isSellClosed(constraints)) {
            return "closed";
        }
    }
    return "normal";
}

function isSellClosed(constraints?: InstrumentTradeConstraints | null): boolean {
    if (constraints == null) {
        return false;
    }
    if (constraints.kind === "CLOSED") {
        return true;
    }
    if ("sellStatus" in constraints) {
        return constraints.sellStatus === "CLOSED";
    }
    return false;
}

function buyStatusText(): string {
    const constraints = props.constraints;
    if (constraints == null) {
        return t("instrument.profile.unknown");
    }
    if (constraints.kind === "OPEN") {
        return t("instrument.profile.buyOpen");
    }
    if (constraints.kind === "LARGE_LIMITED") {
        return t("instrument.profile.buyLimited", { amount: formatMoney(constraints.maxBuyAmount) });
    }
    if (constraints.kind === "BUY_CLOSED" || constraints.kind === "CLOSED") {
        return reasonText(constraints.reason);
    }
    return t("instrument.profile.unknown");
}

function sellStatusText(): string {
    const constraints = props.constraints;
    if (constraints == null || constraints.kind === "UNKNOWN") {
        return t("instrument.profile.unknown");
    }
    if (constraints.kind === "CLOSED") {
        return t("instrument.profile.sellClosed");
    }
    if ("sellStatus" in constraints) {
        if (constraints.sellStatus === "OPEN") {
            return t("instrument.profile.sellOpen");
        }
        if (constraints.sellStatus === "CLOSED") {
            return t("instrument.profile.sellClosed");
        }
    }
    return t("instrument.profile.unknown");
}

function buyStatusTone(): StatusTone {
    const constraints = props.constraints;
    if (constraints == null || constraints.kind === "UNKNOWN") {
        return "unknown";
    }
    if (constraints.kind === "LARGE_LIMITED") {
        return exceedsMaxBuy(constraints) ? "unknown" : "warning";
    }
    if (constraints.kind === "BUY_CLOSED" || constraints.kind === "CLOSED") {
        return "closed";
    }
    return "open";
}

function sellStatusTone(): StatusTone {
    const constraints = props.constraints;
    if (constraints == null || constraints.kind === "UNKNOWN") {
        return "unknown";
    }
    if (isSellClosed(constraints)) {
        return "closed";
    }
    if ("sellStatus" in constraints && constraints.sellStatus === "OPEN") {
        return "open";
    }
    return "unknown";
}

function reasonText(reason?: string): string {
    if (reason === "SUSPENDED") {
        return t("instrument.profile.suspended");
    }
    if (reason === "PERIODIC_CLOSED") {
        return t("instrument.profile.periodicClosed");
    }
    if (reason === "NOT_YET_OPEN") {
        return t("instrument.profile.notYetOpen");
    }
    return t("instrument.profile.buyClosed");
}

function exceedsMaxBuy(constraints: InstrumentTradeConstraints): boolean {
    if (constraints.kind !== "LARGE_LIMITED") {
        return false;
    }
    return constraints.maxBuyAmount.currency === currency.value && amount.value > constraints.maxBuyAmount.amount;
}

function feeRuleTitle(rule: InstrumentFeeRule): string {
    return t(`instrument.profile.feeType.${rule.type}`);
}

function feeRuleValue(rule: InstrumentFeeRule): string {
    if (rule.kind === "FIXED") {
        return formatMoney((rule as FixedFeeRule).fixedAmount);
    }
    if (rule.kind === "ANNUAL_RATE") {
        return rateText((rule as AnnualRateFeeRule).rate, true);
    }
    return rateText((rule as ByAmountFeeRule | ByHoldingDaysFeeRule).rate);
}

function feeRuleRange(rule: InstrumentFeeRule): string {
    if (rule.kind === "FIXED") {
        return t("instrument.profile.fixedFee");
    }
    if (rule.kind === "ANNUAL_RATE") {
        return t("instrument.profile.annualRate");
    }
    if (rule.kind === "BY_HOLDING_DAYS") {
        return holdingDaysRange(rule as ByHoldingDaysFeeRule);
    }
    return amountRange(rule as ByAmountFeeRule);
}

function feeRuleBounds(rule: InstrumentFeeRule): string {
    if (rule.kind !== "BY_AMOUNT") {
        return t("common.none");
    }
    const amountRule = rule as ByAmountFeeRule;
    const min = moneyValueText(amountRule.minFeeAmount);
    const max = moneyValueText(amountRule.maxFeeAmount);
    if (min && max) {
        return t("instrument.profile.feeBoundsRange", { min, max });
    }
    if (min) {
        return t("instrument.profile.minFeeWithValue", { value: min });
    }
    if (max) {
        return t("instrument.profile.maxFeeWithValue", { value: max });
    }
    return t("common.none");
}

function amountRange(rule: ByAmountFeeRule): string {
    const min = moneyValueText(rule.minApplicableAmount);
    const max = moneyValueText(rule.maxApplicableAmount);
    if (min && max) {
        return t("instrument.profile.amountRange", { min, max });
    }
    if (min) {
        return t("instrument.profile.amountAtLeast", { min });
    }
    if (max) {
        return t("instrument.profile.amountBelow", { max });
    }
    return t("instrument.profile.byAmount");
}

function holdingDaysRange(rule: ByHoldingDaysFeeRule): string {
    const min = numberValueText(rule.minHoldingDays);
    const max = numberValueText(rule.maxHoldingDays);
    if (min && max) {
        return t("instrument.profile.daysRange", { min, max });
    }
    if (min) {
        return t("instrument.profile.daysAtLeast", { min });
    }
    if (max) {
        return t("instrument.profile.daysBelow", { max });
    }
    return t("instrument.profile.byHoldingDays");
}

function zoneLabel(zone: FeeZoneKey): string {
    if (zone === "buy") {
        return t("instrument.profile.buyFees");
    }
    if (zone === "hold") {
        return t("instrument.profile.holdingFees");
    }
    return t("instrument.profile.sellFees");
}

function zoneCaption(zone: FeeZoneKey): string {
    if (zone === "hold") {
        return t("instrument.profile.holdingPeriodTotal");
    }
    return t("instrument.profile.oneTimeFee");
}

function zoneLayoutStyle(zone: FeeZoneSummary): Record<string, string> {
    const layout = zoneLayouts.find((item) => item.key === zone.key) as ZoneLayout;
    return {
        left: `${layout.left}%`,
        width: `${layout.width}%`,
    };
}

function lineStyle(line: FeePreviewLine, lines: FeePreviewLine[]): Record<string, string> {
    const index = lines.indexOf(line);
    const widths = lineWidths(lines);
    return {
        width: `${widths[index] ?? 100}%`,
    };
}

function lineWidths(lines: FeePreviewLine[]): number[] {
    if (lines.length === 0) {
        return [];
    }
    if (lines.length === 1) {
        return [100];
    }
    const weights = lines.map(lineAmountWeight);
    const total = sum(weights);
    if (total <= 0) {
        return equalLineWidths(lines.length);
    }
    const minimumWidth = Math.min(8, 100 / lines.length);
    const rawWidths = weights.map((weight) => (weight / total) * 100);
    const fixedWidthTotal = rawWidths.filter((width) => width < minimumWidth).length * minimumWidth;
    const flexibleRawTotal = sum(rawWidths.filter((width) => width >= minimumWidth));
    if (flexibleRawTotal <= 0) {
        return equalLineWidths(lines.length);
    }
    const remainingWidth = Math.max(0, 100 - fixedWidthTotal);
    return rawWidths.map((width) => {
        if (width < minimumWidth) {
            return minimumWidth;
        }
        return (width / flexibleRawTotal) * remainingWidth;
    });
}

function equalLineWidths(count: number): number[] {
    return Array.from({ length: count }, () => 100 / count);
}

function lineAmountWeight(line: FeePreviewLine): number {
    return Math.max(line.amount, 0.01);
}

function feeTone(type: InstrumentFeeType): FeeTone {
    if (type === "COMMISSION" || type === "SUBSCRIPTION_FEE") {
        return "blue";
    }
    if (type === "TRANSFER_FEE") {
        return "cyan";
    }
    if (type === "STAMP_DUTY") {
        return "red";
    }
    if (type === "REDEMPTION_FEE") {
        return "purple";
    }
    if (type === "MANAGEMENT_FEE") {
        return "green";
    }
    if (type === "CUSTODY_FEE") {
        return "emerald";
    }
    if (type === "SALES_SERVICE_FEE") {
        return "amber";
    }
    if (type === "PLATFORM_FEE") {
        return "primary";
    }
    return "muted";
}

function toneClass(tone: FeeTone): string {
    if (tone === "blue") {
        return "bg-chart-2/15 text-chart-2";
    }
    if (tone === "cyan") {
        return "bg-teal-500/15 text-teal-600 dark:text-teal-300";
    }
    if (tone === "red") {
        return "bg-[var(--glow-trend-up)] text-[var(--trend-up)]";
    }
    if (tone === "purple") {
        return "bg-chart-5/15 text-chart-5";
    }
    if (tone === "green") {
        return "bg-chart-3/15 text-chart-3";
    }
    if (tone === "emerald") {
        return "bg-emerald-500/15 text-emerald-600 dark:text-emerald-300";
    }
    if (tone === "amber") {
        return "bg-chart-4/15 text-chart-4";
    }
    if (tone === "primary") {
        return "bg-primary/15 text-primary";
    }
    return "bg-muted text-muted-foreground";
}

function axisLineClass(line: FeePreviewLine): string {
    return `${toneClass(line.tone)} ring-1 ring-current/10`;
}

function axisLineValue(line: FeePreviewLine): string {
    return moneyText(line.amount);
}

function axisLineStateText(): string {
    return t("instrument.profile.currentTier");
}

function statusDotClass(tone: StatusTone): string {
    if (tone === "open") {
        return "bg-chart-3";
    }
    if (tone === "warning") {
        return "bg-chart-4";
    }
    if (tone === "closed") {
        return "bg-[var(--trend-up)]";
    }
    return "bg-muted-foreground";
}

function statusValueClass(tone: StatusTone): string {
    if (tone === "open") {
        return "text-chart-3";
    }
    if (tone === "warning") {
        return "text-chart-4";
    }
    if (tone === "closed") {
        return "text-[var(--trend-up)]";
    }
    return "text-muted-foreground";
}

function zoneClass(zone: FeeZoneSummary): string {
    if (zone.state === "closed") {
        return "opacity-65 saturate-[.8]";
    }
    if (zone.state === "warning") {
        return "opacity-72 saturate-[.82]";
    }
    if (zone.state === "unknown") {
        return "opacity-72 saturate-[.8]";
    }
    return "";
}

function rateText(rate: number, annual = false): string {
    const percent = rate * 100;
    if (percent === 0) {
        return annual ? t("instrument.profile.annualRateValue", { value: "0%" }) : "0%";
    }
    const digits = Math.abs(percent) < 0.01 ? 4 : 2;
    const value = `${formatNumber(percent, digits)}%`;
    return annual ? t("instrument.profile.annualRateValue", { value }) : value;
}

function moneyText(value: number): string {
    return formatMoney({ amount: value, currency: currency.value });
}

function moneyValueText(value?: Money): string | null {
    if (value == null) {
        return null;
    }
    return formatMoney(value);
}

function numberValueText(value?: number): string | null {
    if (value == null) {
        return null;
    }
    return formatNumber(value, 0);
}

function normalizeNumber(value: string, min: number, max: number, fallback: number): number {
    const numeric = Number(value);
    if (!Number.isFinite(numeric)) {
        return fallback;
    }
    return clamp(numeric, min, max);
}

function clamp(value: number, min: number, max: number): number {
    return Math.min(max, Math.max(min, value));
}

function sum(values: number[]): number {
    return values.reduce((total, value) => total + value, 0);
}

function firstSliderValue(values: number[], fallback: number): number {
    const value = values[0];
    return Number.isFinite(value) ? value : fallback;
}

function setAmount(value: number) {
    amountInput.value = String(Math.round(clamp(value, MIN_AMOUNT, MAX_AMOUNT)));
}

function setHoldingDays(value: number) {
    holdingDaysInput.value = String(Math.round(clamp(value, MIN_DAYS, MAX_DAYS)));
}

function commitAmountInput() {
    setAmount(amount.value);
}

function commitHoldingDaysInput() {
    setHoldingDays(holdingDays.value);
}

function ruleKey(rule: InstrumentFeeRule, index?: number): string {
    const suffix = index == null ? "" : `-${index}`;
    return `${rule.type}-${rule.kind}${suffix}`;
}

const zoneLayouts: ZoneLayout[] = [
    { key: "buy", left: 0, width: 24 },
    { key: "hold", left: 24, width: 52 },
    { key: "sell", left: 76, width: 24 },
];
</script>

<template>
  <section class="space-y-4">
    <div class="flex items-center justify-between gap-3">
      <span class="text-sm font-medium text-foreground">{{ t("instrument.profile.feePreview") }}</span>
      <span class="text-[11px] tabular-nums text-muted-foreground">{{ currency }}</span>
    </div>

    <p v-if="!schedule.rules.length" class="text-sm text-muted-foreground">{{ t("instrument.profile.noFeeRules") }}</p>

    <template v-else>
      <div class="flex items-center justify-between gap-3">
        <div
          v-for="status in statusItems"
          :key="status.key"
          class="flex min-w-0 items-center gap-2"
          :class="{ 'flex-row-reverse text-right': status.key === 'sell' }"
        >
          <span class="size-2 shrink-0 rounded-full" :class="statusDotClass(status.tone)" />
          <span class="min-w-0">
            <span class="block text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">{{
              status.label
            }}</span>
            <span class="block truncate text-xs font-semibold" :class="statusValueClass(status.tone)">{{
              status.value
            }}</span>
            <span
              class="block h-3 truncate text-[10px] leading-3 text-muted-foreground transition-opacity duration-200 ease-out"
              :class="{ 'opacity-0': !status.notice }"
            >
              {{ status.notice ?? "" }}
            </span>
          </span>
        </div>
      </div>

      <div class="grid gap-4 rounded-lg bg-muted/20 px-3 py-3 md:grid-cols-2">
        <div class="space-y-2">
          <div class="flex items-baseline justify-between gap-3">
            <label class="text-sm font-medium text-foreground" for="fee-preview-amount">
              {{ t("instrument.profile.tradeAmount") }}
            </label>
            <span class="text-xs tabular-nums text-muted-foreground">{{ formatMoney(amountMoney) }}</span>
          </div>
          <div class="grid grid-cols-[minmax(0,1fr)_7.5rem] items-center gap-3">
            <Slider
              v-model="amountSliderValue"
              class="py-2"
              :min="MIN_AMOUNT_LOG"
              :max="MAX_AMOUNT_LOG"
              :step="0.01"
              :aria-label="t('instrument.profile.tradeAmount')"
            />
            <Input
              id="fee-preview-amount"
              v-model="amountInput"
              type="number"
              inputmode="decimal"
              :min="MIN_AMOUNT"
              :max="MAX_AMOUNT"
              step="1"
              class="h-8 text-sm tabular-nums"
              @blur="commitAmountInput"
              @keydown.enter="commitAmountInput"
            />
          </div>
        </div>

        <div class="space-y-2">
          <div class="flex items-baseline justify-between gap-3">
            <label class="text-sm font-medium text-foreground" for="fee-preview-days">
              {{ t("instrument.profile.holdingDays") }}
            </label>
            <span class="text-xs tabular-nums text-muted-foreground">
              {{ t("instrument.profile.daysValue", { value: holdingDays }) }}
            </span>
          </div>
          <div class="grid grid-cols-[minmax(0,1fr)_7.5rem] items-center gap-3">
            <Slider
              v-model="holdingDaysSliderValue"
              class="py-2"
              :min="MIN_DAYS"
              :max="MAX_DAYS"
              :step="1"
              :aria-label="t('instrument.profile.holdingDays')"
            />
            <Input
              id="fee-preview-days"
              v-model="holdingDaysInput"
              type="number"
              inputmode="numeric"
              :min="MIN_DAYS"
              :max="MAX_DAYS"
              step="1"
              class="h-8 text-sm tabular-nums"
              @blur="commitHoldingDaysInput"
              @keydown.enter="commitHoldingDaysInput"
            />
          </div>
        </div>
      </div>

      <div class="space-y-3">
        <div class="relative h-32">
          <div class="absolute inset-x-0 top-1 bottom-9 overflow-hidden rounded-md">
            <div
              v-for="zone in zones"
              :key="zone.key"
              class="absolute top-0 flex h-full items-stretch transition-[filter,opacity] duration-300 ease-out"
              :class="zoneClass(zone)"
              :style="zoneLayoutStyle(zone)"
            >
              <div v-if="zone.lines.length" class="flex w-full min-w-0 overflow-hidden">
                <Tooltip v-for="line in zone.lines" :key="line.key" :delay-duration="120">
                  <TooltipTrigger as-child>
                    <button
                      type="button"
                      class="flex h-full min-w-0 flex-col items-center justify-center overflow-hidden px-1.5 py-1 text-center outline-none transition-[background-color,color,opacity,width,filter] duration-300 ease-out hover:opacity-90 focus-visible:ring-2 focus-visible:ring-ring/60"
                      :class="axisLineClass(line)"
                      :style="lineStyle(line, zone.lines)"
                    >
                      <span class="max-w-full truncate text-[11px] font-semibold leading-4">{{ line.name }}</span>
                      <span class="max-w-full truncate text-[11px] leading-4 tabular-nums opacity-85">{{
                        axisLineValue(line)
                      }}</span>
                    </button>
                  </TooltipTrigger>
                  <TooltipContent class="max-w-64 text-xs leading-relaxed">
                    <div class="space-y-1">
                      <div class="flex items-center justify-between gap-3">
                        <span class="font-semibold text-foreground">{{ line.name }}</span>
                        <span class="rounded-sm bg-primary/10 px-1.5 py-0.5 text-[10px] text-primary">
                          {{ axisLineStateText() }}
                        </span>
                      </div>
                      <div class="tabular-nums text-foreground">{{ axisLineValue(line) }}</div>
                      <div class="text-muted-foreground">{{ line.value }} / {{ line.range }}</div>
                      <div v-if="line.bounds !== t('common.none')" class="text-muted-foreground">{{ line.bounds }}</div>
                    </div>
                  </TooltipContent>
                </Tooltip>
              </div>
              <div v-else class="h-full w-full bg-muted/20 transition-colors duration-300 ease-out" />
            </div>
          </div>

          <div
            v-for="zone in zones"
            :key="`label-${zone.key}`"
            class="absolute bottom-1 truncate text-center text-[10px] font-semibold uppercase tracking-wider text-muted-foreground"
            :style="zoneLayoutStyle(zone)"
          >
            {{ zone.label }}
          </div>
        </div>

        <div class="grid grid-cols-2 gap-x-4 gap-y-3 md:grid-cols-4">
          <div
            v-for="item in summaryItems"
            :key="item.key"
            class="min-w-0 transition-[filter,opacity] duration-300 ease-out"
            :class="{ 'opacity-72 saturate-[.82]': item.disabled }"
          >
            <div>
              <span class="truncate text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">{{
                item.label
              }}</span>
            </div>
            <div class="mt-0.5 truncate text-sm font-semibold tabular-nums text-foreground">
              {{ item.value }}
            </div>
            <div class="truncate text-xs text-muted-foreground">{{ item.caption }}</div>
          </div>
        </div>
      </div>

      <div>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          class="h-8 px-0 text-muted-foreground hover:bg-transparent hover:text-foreground"
          @click="detailsOpen = !detailsOpen"
        >
          <ChevronDown class="size-3.5 transition-transform" :class="{ 'rotate-180': detailsOpen }" />
          {{ detailsOpen ? t("instrument.profile.hideFeeDetails") : t("instrument.profile.showFeeDetails") }}
        </Button>

        <div v-show="detailsOpen" class="mt-2 overflow-hidden rounded-lg bg-muted/20">
          <div
            class="hidden grid-cols-[5.5rem_minmax(0,1fr)_minmax(0,1fr)_5rem_6rem] gap-3 px-3 py-2 text-xs text-muted-foreground lg:grid"
          >
            <span>{{ t("instrument.profile.feeScope") }}</span>
            <span>{{ t("instrument.profile.feeName") }}</span>
            <span>{{ t("instrument.profile.feeRange") }}</span>
            <span>{{ t("instrument.profile.feeValue") }}</span>
            <span class="text-right">{{ t("instrument.profile.feeEstimate") }}</span>
          </div>
          <div
            v-for="row in detailRows"
            :key="row.key"
            class="grid gap-1 px-3 py-2 lg:grid-cols-[5.5rem_minmax(0,1fr)_minmax(0,1fr)_5rem_6rem] lg:gap-3"
            :class="{ 'bg-accent/30': row.current, 'opacity-55': !row.current && row.previewed }"
          >
            <div class="flex items-center gap-2 text-xs text-muted-foreground lg:text-sm">
              <span>{{ row.group }}</span>
              <span v-if="row.current" class="rounded-sm bg-primary/10 px-1.5 py-0.5 text-[11px] text-primary">
                {{ t("instrument.profile.currentTier") }}
              </span>
            </div>
            <div class="text-sm font-medium text-foreground">{{ row.name }}</div>
            <div class="text-sm text-muted-foreground">
              {{ row.range }}
              <span v-if="row.bounds !== t('common.none')" class="text-xs"> · {{ row.bounds }}</span>
            </div>
            <div class="text-sm tabular-nums text-muted-foreground">{{ row.value }}</div>
            <div class="text-sm font-semibold tabular-nums text-foreground lg:text-right">{{ row.estimate }}</div>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>
