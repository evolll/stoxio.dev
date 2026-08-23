<script setup lang="ts">
import { computed, reactive, watch } from "vue";
import { useI18n } from "vue-i18n";
import type { AiCreditOfferType, AiCreditStrategyOffer } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";

const props = defineProps<{
    open: boolean;
    offer: AiCreditStrategyOffer | null;
}>();

const emit = defineEmits<{
    close: [];
    save: [offer: AiCreditStrategyOffer];
}>();

const { t } = useI18n();
const isEditing = computed(() => props.offer !== null);
const form = reactive({
    resourceId: "",
    type: "TOP_UP" as AiCreditOfferType,
    enabled: true,
    displayOrder: "0",
    priceAmount: "",
    priceCurrency: "CNY",
    baseCredits: "",
    validityDays: "",
    maximumPurchasesPerUser: "",
});

watch(
    () => props.open,
    (open) => {
        if (open) {
            resetForm(props.offer);
        }
    },
);

watch(
    () => props.offer,
    (offer) => {
        if (props.open) {
            resetForm(offer);
        }
    },
);

function resetForm(offer: AiCreditStrategyOffer | null) {
    form.resourceId = offer?.resourceId ?? "";
    form.type = offer?.type ?? "TOP_UP";
    form.enabled = offer?.enabled ?? true;
    form.displayOrder = String(offer?.displayOrder ?? 0);
    form.priceAmount = offer?.price.amount ?? "";
    form.priceCurrency = offer?.price.currency ?? "CNY";
    form.baseCredits = offer ? creditsOf(offer.baseCreditsMicros) : "";
    form.validityDays = offer?.validityDays == null ? "" : String(offer.validityDays);
    form.maximumPurchasesPerUser = offer?.maximumPurchasesPerUser == null ? "" : String(offer.maximumPurchasesPerUser);
}

function close() {
    emit("close");
}

function submit() {
    const baseCreditsMicros = parseMicros(form.baseCredits);
    if (!form.priceAmount.trim() || !form.priceCurrency.trim() || baseCreditsMicros == null || baseCreditsMicros <= 0) {
        return;
    }
    const displayOrder = Number(form.displayOrder);
    if (!Number.isSafeInteger(displayOrder) || displayOrder < 0) {
        return;
    }
    emit("save", {
        resourceId: form.resourceId.trim(),
        type: form.type,
        enabled: form.enabled,
        displayOrder,
        price: {
            amount: form.priceAmount.trim(),
            currency: form.priceCurrency.trim().toUpperCase(),
        },
        baseCreditsMicros,
        validityDays: positiveInt(form.validityDays),
        maximumPurchasesPerUser: positiveInt(form.maximumPurchasesPerUser),
    });
}

function creditsOf(micros: number): string {
    return (micros / 1_000_000).toFixed(6);
}

function parseMicros(value: string): number | null {
    const text = value.trim();
    if (!isDecimal(text)) {
        return null;
    }
    const micros = Math.round(Number(text) * 1_000_000);
    return Number.isSafeInteger(micros) ? micros : null;
}

function positiveInt(value: string): number | null {
    const text = value.trim();
    if (!text) {
        return null;
    }
    for (const character of text) {
        if (character < "0" || character > "9") {
            return null;
        }
    }
    const parsed = Number(text);
    return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : null;
}

function isDecimal(value: string): boolean {
    let decimalPoint = false;
    let digits = 0;
    let fractionalDigits = 0;
    for (const character of value) {
        if (character >= "0" && character <= "9") {
            digits += 1;
            if (decimalPoint) {
                fractionalDigits += 1;
            }
            continue;
        }
        if (character === "." && !decimalPoint) {
            decimalPoint = true;
            continue;
        }
        return false;
    }
    return digits > 0 && fractionalDigits <= 6;
}
</script>

<template>
  <Dialog :open="open" @update:open="(value) => !value && close()">
    <DialogContent class="max-h-[calc(100dvh-1rem)] w-[calc(100%-1rem)] max-w-xl overflow-y-auto p-4 sm:p-6">
      <DialogHeader>
        <DialogTitle>{{
          isEditing ? t("admin.credit.offers.editTitle") : t("admin.credit.offers.newTitle")
        }}</DialogTitle>
      </DialogHeader>

      <form class="space-y-4" @submit.prevent="submit">
        <div class="grid gap-3 sm:grid-cols-2">
          <div class="space-y-1.5 sm:col-span-2">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.resourceId") }}</label>
            <Input v-model="form.resourceId" disabled :placeholder="t('admin.credit.resourceIdGenerated')" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.type") }}</label>
            <Select v-model="form.type">
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="TOP_UP">{{ t("admin.credit.offerTypes.TOP_UP") }}</SelectItem>
                <SelectItem value="SUBSCRIPTION">{{ t("admin.credit.offerTypes.SUBSCRIPTION") }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.displayOrder") }}</label>
            <Input v-model="form.displayOrder" inputmode="numeric" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.priceAmount") }}</label>
            <Input v-model="form.priceAmount" inputmode="decimal" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.priceCurrency") }}</label>
            <Input v-model="form.priceCurrency" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.baseCredits") }}</label>
            <Input v-model="form.baseCredits" inputmode="decimal" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.validityDays") }}</label>
            <Input v-model="form.validityDays" inputmode="numeric" :placeholder="t('admin.credit.optional')" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.offers.maximumPurchasesPerUser") }}</label>
            <Input
              v-model="form.maximumPurchasesPerUser"
              inputmode="numeric"
              :placeholder="t('admin.credit.optional')"
            />
          </div>
          <label class="flex items-center gap-2 text-sm font-medium sm:col-span-2">
            <Checkbox v-model="form.enabled" />
            {{ t("admin.credit.offers.enabled") }}
          </label>
        </div>

        <DialogFooter>
          <Button type="button" variant="outline" @click="close">{{ t("common.cancel") }}</Button>
          <Button type="submit">{{ t("common.save") }}</Button>
        </DialogFooter>
      </form>
    </DialogContent>
  </Dialog>
</template>
