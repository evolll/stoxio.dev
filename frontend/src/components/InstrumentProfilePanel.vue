<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Badge } from "@/components/ui/badge";
import { marketApi } from "@/lib/services";
import { formatMoney, formatNumber } from "@/lib/format";
import InstrumentFeePreview from "@/components/InstrumentFeePreview.vue";
import type {
    InstrumentFeeScheduleProfile,
    InstrumentProfile,
    InstrumentTradeConstraints,
    InstrumentTradeConstraintsProfile,
    Money,
} from "@/lib/types";

interface ProfileFact {
    key: string;
    label: string;
    value: string;
}

const props = defineProps<{
    instrumentId: string;
    fallbackCurrency?: string;
}>();

const { t } = useI18n();

const tradeProfile = ref<InstrumentProfile | null>(null);
const feeProfile = ref<InstrumentProfile | null>(null);
const loading = shallowRef(false);
let loadToken = 0;

const tradeConstraints = computed(() => {
    const payload = tradeProfile.value?.payload;
    if (payload?.profileType !== "TRADE_CONSTRAINTS") {
        return null;
    }
    return (payload as InstrumentTradeConstraintsProfile).constraints;
});

const feeSchedule = computed(() => {
    const payload = feeProfile.value?.payload;
    if (payload?.profileType !== "FEE_SCHEDULE") {
        return null;
    }
    return (payload as InstrumentFeeScheduleProfile).schedule;
});

const hasProfile = computed(() => tradeConstraints.value !== null || feeSchedule.value !== null);

const effectiveDate = computed(() => {
    return tradeProfile.value?.effectiveDate ?? feeProfile.value?.effectiveDate ?? null;
});

const tradeFacts = computed<ProfileFact[]>(() => {
    const constraints = tradeConstraints.value;
    if (constraints == null) {
        return [];
    }
    const facts: ProfileFact[] = [
        {
            key: "buy",
            label: t("instrument.profile.buy"),
            value: buyText(constraints),
        },
        {
            key: "sell",
            label: t("instrument.profile.sell"),
            value: sellText(constraints),
        },
    ];

    const minBuyAmount = visibleMinBuyAmount(constraints);
    if (minBuyAmount != null) {
        facts.push({
            key: "minBuy",
            label: t("instrument.profile.minBuy"),
            value: formatMoney(minBuyAmount),
        });
    }
    if (constraints.kind === "LARGE_LIMITED") {
        facts.push({
            key: "maxBuy",
            label: t("instrument.profile.maxBuy"),
            value: formatMoney(constraints.maxBuyAmount),
        });
    }
    if ("buyStepAmount" in constraints && constraints.buyStepAmount) {
        facts.push({
            key: "buyStep",
            label: t("instrument.profile.buyStep"),
            value: formatMoney(constraints.buyStepAmount),
        });
    }
    if ("minSellQuantity" in constraints && constraints.minSellQuantity != null) {
        facts.push({
            key: "minSell",
            label: t("instrument.profile.minSell"),
            value: formatNumber(constraints.minSellQuantity, 2),
        });
    }
    if ("sellStepQuantity" in constraints && constraints.sellStepQuantity != null) {
        facts.push({
            key: "sellStep",
            label: t("instrument.profile.sellStep"),
            value: formatNumber(constraints.sellStepQuantity, 2),
        });
    }
    return facts;
});

async function load() {
    const token = ++loadToken;
    loading.value = true;
    try {
        const result = await marketApi.profiles(props.instrumentId).catch(() => null);
        if (token !== loadToken) {
            return;
        }
        tradeProfile.value = profileOf(result?.profiles ?? [], "TRADE_CONSTRAINTS");
        feeProfile.value = profileOf(result?.profiles ?? [], "FEE_SCHEDULE");
    } finally {
        if (token === loadToken) {
            loading.value = false;
        }
    }
}

function profileOf(profiles: InstrumentProfile[], type: InstrumentProfile["profileType"]): InstrumentProfile | null {
    return profiles.find((profile) => profile.profileType === type) ?? null;
}

function buyText(constraints: InstrumentTradeConstraints): string {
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

function sellText(constraints: InstrumentTradeConstraints): string {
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

function tradeKindText(kind: InstrumentTradeConstraints["kind"]): string {
    return t(`instrument.profile.kind.${kind}`);
}

function visibleMinBuyAmount(constraints: InstrumentTradeConstraints): Money | null {
    if (!("minBuyAmount" in constraints) || !constraints.minBuyAmount) {
        return null;
    }
    if (constraints.kind !== "LARGE_LIMITED") {
        return constraints.minBuyAmount;
    }
    return sameMoney(constraints.minBuyAmount, constraints.maxBuyAmount) ? null : constraints.minBuyAmount;
}

function sameMoney(left: Money, right: Money): boolean {
    return left.currency === right.currency && left.amount === right.amount;
}

watch(() => props.instrumentId, load, { immediate: true });
</script>

<template>
  <section>
    <div class="mb-2 flex items-center justify-between gap-3">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ t("instrument.profile.title") }}
      </span>
      <span v-if="effectiveDate" class="text-[11px] tabular-nums text-muted-foreground">
        {{ effectiveDate }}
      </span>
    </div>

    <div v-if="loading && !hasProfile" class="space-y-2">
      <div class="skeleton h-12 rounded-lg" />
      <div class="skeleton h-12 rounded-lg" />
    </div>

    <div v-else-if="hasProfile" class="space-y-4">
      <div v-if="tradeConstraints" class="py-3">
        <div class="mb-3 flex items-center justify-between gap-3">
          <span class="text-sm font-medium text-foreground">{{ t("instrument.profile.trade") }}</span>
          <Badge variant="secondary" class="text-[10px]">{{ tradeKindText(tradeConstraints.kind) }}</Badge>
        </div>
        <div class="grid grid-cols-2 gap-x-4 gap-y-3">
          <div v-for="fact in tradeFacts" :key="fact.key" class="min-w-0">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ fact.label }}</div>
            <div class="mt-0.5 truncate text-sm font-semibold tabular-nums text-foreground">{{ fact.value }}</div>
          </div>
        </div>
      </div>

      <InstrumentFeePreview
        v-if="feeSchedule"
        :schedule="feeSchedule"
        :constraints="tradeConstraints"
        :fallback-currency="fallbackCurrency"
      />
    </div>

    <p v-else class="text-sm text-muted-foreground">{{ t("instrument.profile.noProfile") }}</p>
  </section>
</template>
