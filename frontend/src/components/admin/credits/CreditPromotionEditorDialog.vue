<script setup lang="ts">
import { computed, reactive, watch } from "vue";
import { useI18n } from "vue-i18n";
import type { AiCreditPromotionConditionType, AiCreditStrategyPromotion } from "@/lib/types";
import DateTimePicker from "@/components/DateTimePicker.vue";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";

const props = defineProps<{
    open: boolean;
    promotion: AiCreditStrategyPromotion | null;
}>();

const emit = defineEmits<{
    close: [];
    save: [promotion: AiCreditStrategyPromotion];
}>();

const { t } = useI18n();
const isEditing = computed(() => props.promotion !== null);
const form = reactive({
    resourceId: "",
    enabled: true,
    priority: "0",
    conditionType: "ALL_USERS" as AiCreditPromotionConditionType,
    conditionValue: "",
    bonusCredits: "",
    discountBasisPoints: "0",
    startsAt: "",
    endsAt: "",
});

const needsConditionValue = computed(
    () => form.conditionType === "USER_ROLE" || form.conditionType === "INVITATION_CODE",
);

watch(
    () => props.open,
    (open) => {
        if (open) {
            resetForm(props.promotion);
        }
    },
);

watch(
    () => props.promotion,
    (promotion) => {
        if (props.open) {
            resetForm(promotion);
        }
    },
);

function resetForm(promotion: AiCreditStrategyPromotion | null) {
    form.resourceId = promotion?.resourceId ?? "";
    form.enabled = promotion?.enabled ?? true;
    form.priority = String(promotion?.priority ?? 0);
    form.conditionType = promotion?.condition.type ?? "ALL_USERS";
    form.conditionValue = promotion?.condition.value ?? "";
    form.bonusCredits = promotion ? creditsOf(promotion.benefit.bonusMicros) : "";
    form.discountBasisPoints = String(promotion?.benefit.discountBasisPoints ?? 0);
    form.startsAt = promotion?.startsAt ?? "";
    form.endsAt = promotion?.endsAt ?? "";
}

function close() {
    emit("close");
}

function submit() {
    const priority = Number(form.priority);
    if (!Number.isSafeInteger(priority) || priority < 0) {
        return;
    }
    const conditionValue = needsConditionValue.value ? form.conditionValue.trim() : null;
    if (needsConditionValue.value && !conditionValue) {
        return;
    }
    const bonusMicros = parseMicros(form.bonusCredits);
    if (bonusMicros == null || bonusMicros < 0) {
        return;
    }
    const discountBasisPoints = Number(form.discountBasisPoints);
    if (!Number.isSafeInteger(discountBasisPoints) || discountBasisPoints < 0 || discountBasisPoints > 10_000) {
        return;
    }
    emit("save", {
        resourceId: form.resourceId.trim(),
        enabled: form.enabled,
        priority,
        condition: {
            type: form.conditionType,
            value: conditionValue,
        },
        benefit: {
            bonusMicros,
            discountBasisPoints,
        },
        startsAt: form.startsAt || null,
        endsAt: form.endsAt || null,
    });
}

function creditsOf(micros: number): string {
    return (micros / 1_000_000).toFixed(6);
}

function parseMicros(value: string): number | null {
    const text = value.trim();
    if (!text || !isDecimal(text)) {
        return null;
    }
    const micros = Math.round(Number(text) * 1_000_000);
    return Number.isSafeInteger(micros) ? micros : null;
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
          isEditing ? t("admin.credit.promotions.editTitle") : t("admin.credit.promotions.newTitle")
        }}</DialogTitle>
      </DialogHeader>

      <form class="space-y-4" @submit.prevent="submit">
        <div class="grid gap-3 sm:grid-cols-2">
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.resourceId") }}</label>
            <Input v-model="form.resourceId" disabled :placeholder="t('admin.credit.resourceIdGenerated')" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.priority") }}</label>
            <Input v-model="form.priority" inputmode="numeric" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.conditionType") }}</label>
            <Select v-model="form.conditionType">
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="ALL_USERS">{{ t("admin.credit.promotionConditions.ALL_USERS") }}</SelectItem>
                <SelectItem value="FIRST_PURCHASE">{{
                  t("admin.credit.promotionConditions.FIRST_PURCHASE")
                }}</SelectItem>
                <SelectItem value="USER_ROLE">{{ t("admin.credit.promotionConditions.USER_ROLE") }}</SelectItem>
                <SelectItem value="INVITATION_CODE">{{
                  t("admin.credit.promotionConditions.INVITATION_CODE")
                }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div v-if="needsConditionValue" class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.conditionValue") }}</label>
            <Input v-model="form.conditionValue" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.bonusCredits") }}</label>
            <Input v-model="form.bonusCredits" inputmode="decimal" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.discountBasisPoints") }}</label>
            <Input v-model="form.discountBasisPoints" inputmode="numeric" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.startsAt") }}</label>
            <div class="flex items-center gap-2">
              <DateTimePicker
                v-model="form.startsAt"
                class="min-w-0 flex-1"
                :placeholder="t('admin.credit.optional')"
              />
              <Button type="button" variant="ghost" size="sm" :disabled="!form.startsAt" @click="form.startsAt = ''">
                {{ t("common.clear") }}
              </Button>
            </div>
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.promotions.endsAt") }}</label>
            <div class="flex items-center gap-2">
              <DateTimePicker v-model="form.endsAt" class="min-w-0 flex-1" :placeholder="t('admin.credit.optional')" />
              <Button type="button" variant="ghost" size="sm" :disabled="!form.endsAt" @click="form.endsAt = ''">
                {{ t("common.clear") }}
              </Button>
            </div>
          </div>
          <label class="flex items-center gap-2 text-sm font-medium sm:col-span-2">
            <Checkbox v-model="form.enabled" />
            {{ t("admin.credit.promotions.enabled") }}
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
