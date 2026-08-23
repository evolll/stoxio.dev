<script setup lang="ts">
import { computed, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { ChevronDown, Info, Loader2 } from "lucide-vue-next";
import { portfolioApi } from "@/lib/services";
import { formatMoney, formatNumber } from "@/lib/format";
import { usePrefsStore } from "@/stores/prefs";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import DateTimePicker from "@/components/DateTimePicker.vue";
import type { FeeInclusion, TradeView } from "@/lib/types";

type FeeStatement = "UNKNOWN" | FeeInclusion;

const props = defineProps<{
    open: boolean;
    instrumentId: string;
    instrumentName?: string;
    initialSide?: "buy" | "sell";
    currentPrice?: number;
    currentCurrency?: string;
    maxSellQty?: number;
}>();

const emit = defineEmits<{
    "update:open": [value: boolean];
    success: [trade: TradeView];
}>();

const { t } = useI18n();
const prefs = usePrefsStore();

const CURRENCY_OPTIONS = ["USD", "CNY", "HKD", "EUR", "JPY", "GBP"];

const side = shallowRef<"buy" | "sell">("buy");
const amount = shallowRef("");
const tradedAt = shallowRef("");
const currency = shallowRef("");
const manualPrice = shallowRef("");
const totalFee = shallowRef("");
const feeStatement = shallowRef<FeeStatement>("UNKNOWN");
const showAdvanced = shallowRef(false);
const submitting = shallowRef(false);
const priceWarning = shallowRef("");

const effectiveCurrency = computed(() => currency.value || props.currentCurrency || prefs.displayCurrency);
const amountValue = computed(() => Number(amount.value));
const totalFeeValue = computed(() => Number(totalFee.value));
const hasTotalFee = computed(() => totalFee.value.trim().length > 0);
const feeInclusion = computed<FeeInclusion | undefined>(() =>
    feeStatement.value === "UNKNOWN" ? undefined : feeStatement.value,
);
const hasRequiredFeeInclusion = computed(() => !hasTotalFee.value || feeInclusion.value != null);
const validTotalFee = computed(() => {
    if (!hasTotalFee.value) {
        return true;
    }
    if (!Number.isFinite(totalFeeValue.value) || totalFeeValue.value <= 0) {
        return false;
    }
    return side.value !== "buy" || feeInclusion.value !== "INCLUDED" || totalFeeValue.value < amountValue.value;
});
const canSubmit = computed(
    () =>
        Number.isFinite(amountValue.value) &&
        amountValue.value > 0 &&
        hasRequiredFeeInclusion.value &&
        validTotalFee.value &&
        !submitting.value,
);

const estimatedShares = computed(() => {
    const price = manualPrice.value ? Number(manualPrice.value) : props.currentPrice;
    if (!amountValue.value || !price || price <= 0) {
        return null;
    }
    const tradableAmount =
        side.value === "buy" && feeInclusion.value === "INCLUDED"
            ? amountValue.value - Math.max(totalFeeValue.value, 0)
            : amountValue.value;
    if (tradableAmount <= 0) {
        return null;
    }
    return tradableAmount / price;
});

watch(manualPrice, (val) => {
    if (!val || !props.currentPrice) {
        priceWarning.value = "";
        return;
    }
    const manual = Number(val);
    if (!manual || manual <= 0) {
        priceWarning.value = "";
        return;
    }
    const diff = Math.abs(manual - props.currentPrice) / props.currentPrice;
    if (diff > 0.05) {
        priceWarning.value = t("trade.priceWarning", {
            diff: (diff * 100).toFixed(1),
            current: formatMoney(props.currentPrice, props.currentCurrency),
        });
    } else {
        priceWarning.value = "";
    }
});

async function submit() {
    if (!canSubmit.value) {
        if (hasTotalFee.value && !hasRequiredFeeInclusion.value) {
            priceWarning.value = t("trade.selectFeeInclusion");
        } else if (hasTotalFee.value && !validTotalFee.value) {
            priceWarning.value = t("trade.invalidFee");
        }
        return;
    }

    if (side.value === "sell" && props.maxSellQty != null) {
        const price = manualPrice.value ? Number(manualPrice.value) : props.currentPrice;
        if (price && Number.isFinite(price) && amountValue.value / price > props.maxSellQty) {
            priceWarning.value = t("trade.exceedsPosition");
            return;
        }
    }

    submitting.value = true;
    priceWarning.value = "";
    try {
        const fee = hasTotalFee.value ? { amount: totalFeeValue.value, currency: effectiveCurrency.value } : undefined;
        const signedAmount = side.value === "sell" ? -amountValue.value : amountValue.value;
        const trade = await portfolioApi.trade(props.instrumentId, {
            amount: signedAmount,
            tradedAt: tradedAtValue(),
            currency: effectiveCurrency.value,
            manualPrice: manualPrice.value ? Number(manualPrice.value) : undefined,
            totalFee: fee,
            feeDetail: feeInclusion.value
                ? {
                      inclusion: feeInclusion.value,
                      lines: [],
                  }
                : undefined,
        });
        resetForm();
        emit("update:open", false);
        emit("success", trade);
    } catch {
        priceWarning.value = t("trade.failed");
    } finally {
        submitting.value = false;
    }
}

function resetForm() {
    amount.value = "";
    tradedAt.value = "";
    currency.value = "";
    manualPrice.value = "";
    totalFee.value = "";
    feeStatement.value = "UNKNOWN";
    showAdvanced.value = false;
    priceWarning.value = "";
}

function tradedAtValue(): string {
    return tradedAt.value || new Date().toISOString();
}

watch(
    () => props.open,
    (open) => {
        if (open) {
            side.value = props.initialSide ?? "buy";
        } else {
            resetForm();
        }
    },
);
</script>

<template>
  <Dialog :open="open" @update:open="emit('update:open', $event)">
    <DialogContent class="max-w-sm">
      <DialogHeader>
        <DialogTitle>
          {{ t("trade.title", { symbol: instrumentName || instrumentId }) }}
        </DialogTitle>
      </DialogHeader>

      <div class="space-y-4">
        <!-- Buy / Sell toggle -->
        <div class="flex rounded-lg bg-muted p-1">
          <button
            class="flex-1 rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
            :class="side === 'buy' ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
            @click="side = 'buy'"
          >
            {{ t("trade.buy") }}
          </button>
          <button
            class="flex-1 rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
            :class="side === 'sell' ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
            @click="side = 'sell'"
          >
            {{ t("trade.sell") }}
          </button>
        </div>

        <!-- Amount -->
        <div>
          <label class="mb-1.5 block text-sm font-medium"> {{ t("trade.amount") }} ({{ effectiveCurrency }}) </label>
          <Input v-model="amount" type="number" :placeholder="t('trade.amountPlaceholder')" min="0" step="any" />
        </div>

        <!-- Date & Time -->
        <div>
          <label class="mb-1.5 block text-sm font-medium">{{ t("trade.date") }}</label>
          <DateTimePicker v-model="tradedAt" :placeholder="t('trade.dateHint')" />
        </div>

        <!-- Estimated shares -->
        <div v-if="estimatedShares != null" class="rounded-lg bg-muted/50 px-3 py-2 text-sm text-muted-foreground">
          <span v-if="side === 'buy'">
            {{ t("trade.estimatedBuy", { shares: formatNumber(estimatedShares, 2) }) }}
          </span>
          <span v-else>
            {{ t("trade.estimatedSell", { shares: formatNumber(estimatedShares, 2) }) }}
          </span>
          <span v-if="currentPrice"> @ {{ formatMoney(currentPrice, currentCurrency) }}</span>
        </div>

        <!-- Advanced settings toggle -->
        <button
          class="flex items-center gap-1 text-xs text-muted-foreground hover:text-foreground transition-colors"
          @click="showAdvanced = !showAdvanced"
        >
          <ChevronDown class="size-3 transition-transform" :class="{ 'rotate-180': showAdvanced }" />
          {{ t("trade.advanced") }}
        </button>

        <!-- Advanced fields -->
        <div v-show="showAdvanced" class="space-y-3">
          <div>
            <label class="mb-1.5 block text-xs font-medium">{{ t("trade.currency") }}</label>
            <Select v-model="currency">
              <SelectTrigger class="h-9">
                <SelectValue :placeholder="effectiveCurrency" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem v-for="c in CURRENCY_OPTIONS" :key="c" :value="c">{{ c }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div>
            <label class="mb-1.5 block text-xs font-medium">{{ t("trade.manualPrice") }}</label>
            <Input
              v-model="manualPrice"
              type="number"
              :placeholder="t('trade.manualPricePlaceholder')"
              min="0"
              step="any"
            />
            <p class="mt-1 text-xs text-muted-foreground">{{ t("trade.manualPriceHint") }}</p>
          </div>
          <div class="grid grid-cols-[minmax(0,1fr)_9rem] gap-2">
            <div>
              <label class="mb-1.5 block text-xs font-medium">{{ t("trade.totalFee") }}</label>
              <Input
                v-model="totalFee"
                type="number"
                :placeholder="t('trade.totalFeePlaceholder')"
                min="0"
                step="any"
              />
            </div>
            <div>
              <label class="mb-1.5 flex items-center gap-1 text-xs font-medium">
                <span>{{ t("trade.feeInclusion") }}</span>
                <Tooltip>
                  <TooltipTrigger as-child>
                    <button
                      type="button"
                      class="inline-flex text-muted-foreground hover:text-foreground"
                      :aria-label="t('trade.feeInclusionHelp')"
                    >
                      <Info class="size-3.5" />
                    </button>
                  </TooltipTrigger>
                  <TooltipContent class="max-w-56 text-xs leading-relaxed">
                    {{ t("trade.feeInclusionHelp") }}
                  </TooltipContent>
                </Tooltip>
              </label>
              <Select v-model="feeStatement">
                <SelectTrigger class="h-9">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="UNKNOWN">{{ t("trade.feeUnknown") }}</SelectItem>
                  <SelectItem value="EXCLUDED">{{ t("trade.feeExcluded") }}</SelectItem>
                  <SelectItem value="INCLUDED">{{ t("trade.feeIncluded") }}</SelectItem>
                </SelectContent>
              </Select>
            </div>
          </div>
        </div>

        <!-- Warning -->
        <p v-if="priceWarning" class="text-xs text-amber-600 dark:text-amber-500">
          {{ priceWarning }}
        </p>

        <!-- Submit -->
        <Button class="w-full" :disabled="!canSubmit" @click="submit">
          <Loader2 v-if="submitting" class="size-4 animate-spin" />
          <span v-else>
            {{ side === "buy" ? t("trade.confirmBuy") : t("trade.confirmSell") }}
          </span>
        </Button>
      </div>
    </DialogContent>
  </Dialog>
</template>
