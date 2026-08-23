<script setup lang="ts">
import { computed, onMounted, ref, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { Loader2 } from "lucide-vue-next";
import { userApi } from "@/lib/services";
import type {
    InvestmentInstrumentType,
    InvestmentPreference,
    InvestmentRiskLevel,
    InvestmentTimeHorizon,
} from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { Slider } from "@/components/ui/slider";

const { t } = useI18n();
const riskLevels: InvestmentRiskLevel[] = ["CONSERVATIVE", "BALANCED", "GROWTH"];
const horizons: InvestmentTimeHorizon[] = ["SHORT", "MEDIUM", "LONG"];
const instrumentTypes: InvestmentInstrumentType[] = ["STOCK", "ETF", "FUND"];

const preference = ref<InvestmentPreference | null>(null);
const maximumDrawdownPercent = ref<number[]>([25]);
const excludedInstrumentIds = shallowRef("");
const excludedCategories = shallowRef("");
const loading = shallowRef(true);
const saving = shallowRef(false);

const drawdownLabel = computed(() => `${maximumDrawdownPercent.value[0] ?? 25}%`);

async function load() {
    loading.value = true;
    try {
        const loaded = await userApi.getInvestmentPreference();
        preference.value = loaded;
        maximumDrawdownPercent.value = [Math.round(loaded.maximumDrawdown * 100)];
        excludedInstrumentIds.value = loaded.excludedInstrumentIds.join(", ");
        excludedCategories.value = loaded.excludedCategories.join(", ");
    } catch {
        toast.error(t("settings.investmentPreference.loadFailed"));
    } finally {
        loading.value = false;
    }
}

function isTypeAllowed(type: InvestmentInstrumentType): boolean {
    return preference.value?.allowedInstrumentTypes.includes(type) ?? false;
}

function toggleType(type: InvestmentInstrumentType, allowed: boolean) {
    const current = preference.value;
    if (current == null) {
        return;
    }
    const types = allowed
        ? Array.from(new Set([...current.allowedInstrumentTypes, type]))
        : current.allowedInstrumentTypes.filter((item) => item !== type);
    if (types.length > 0) {
        preference.value = { ...current, allowedInstrumentTypes: types };
    }
}

function parseList(value: string): string[] {
    return Array.from(
        new Set(
            value
                .split(",")
                .map((item) => item.trim())
                .filter(Boolean),
        ),
    );
}

async function save() {
    const current = preference.value;
    if (current == null || saving.value) {
        return;
    }
    saving.value = true;
    try {
        preference.value = await userApi.updateInvestmentPreference({
            ...current,
            maximumDrawdown: (maximumDrawdownPercent.value[0] ?? 25) / 100,
            excludedInstrumentIds: parseList(excludedInstrumentIds.value),
            excludedCategories: parseList(excludedCategories.value),
        });
        toast.success(t("settings.saved"));
    } catch {
        toast.error(t("settings.saveFailed"));
    } finally {
        saving.value = false;
    }
}

onMounted(load);
</script>

<template>
  <section>
    <div>
      <h2 class="text-sm font-medium">{{ t("settings.investmentPreference.title") }}</h2>
    </div>

    <div v-if="loading" class="mt-4 space-y-3">
      <div class="skeleton h-9 rounded" />
      <div class="skeleton h-9 rounded" />
    </div>

    <div v-else-if="preference" class="mt-4 space-y-5">
      <div>
        <div class="mb-2 text-xs text-muted-foreground">{{ t("settings.investmentPreference.riskLevel") }}</div>
        <div class="flex items-center rounded-md bg-muted/50 p-0.5">
          <button
            v-for="level in riskLevels"
            :key="level"
            type="button"
            class="min-w-0 flex-1 rounded px-2 py-1.5 text-xs font-medium transition-colors"
            :class="
              preference.riskLevel === level
                ? 'bg-background text-foreground'
                : 'text-muted-foreground hover:text-foreground'
            "
            @click="preference = { ...preference, riskLevel: level }"
          >
            {{ t(`settings.investmentPreference.risk.${level}`) }}
          </button>
        </div>
      </div>

      <div>
        <div class="mb-3 flex items-center justify-between gap-3 text-xs text-muted-foreground">
          <span>{{ t("settings.investmentPreference.maximumDrawdown") }}</span>
          <span class="font-medium tabular-nums text-foreground">{{ drawdownLabel }}</span>
        </div>
        <Slider v-model="maximumDrawdownPercent" :min="5" :max="60" :step="1" />
      </div>

      <div>
        <div class="mb-2 text-xs text-muted-foreground">{{ t("settings.investmentPreference.defaultHorizon") }}</div>
        <div class="flex items-center rounded-md bg-muted/50 p-0.5">
          <button
            v-for="horizon in horizons"
            :key="horizon"
            type="button"
            class="min-w-0 flex-1 rounded px-2 py-1.5 text-xs font-medium transition-colors"
            :class="
              preference.defaultHorizon === horizon
                ? 'bg-background text-foreground'
                : 'text-muted-foreground hover:text-foreground'
            "
            @click="preference = { ...preference, defaultHorizon: horizon }"
          >
            {{ t(`recommendation.horizonLabel.${horizon}`) }}
          </button>
        </div>
      </div>

      <div>
        <div class="mb-2 text-xs text-muted-foreground">{{ t("settings.investmentPreference.instrumentTypes") }}</div>
        <div class="flex flex-wrap gap-x-5 gap-y-2">
          <label v-for="type in instrumentTypes" :key="type" class="flex items-center gap-2 text-sm">
            <Checkbox :model-value="isTypeAllowed(type)" @update:model-value="toggleType(type, $event === true)" />
            <span>{{ t(`recommendation.type.${type}`) }}</span>
          </label>
        </div>
      </div>

      <div class="space-y-3">
        <div>
          <label class="mb-1.5 block text-xs text-muted-foreground">
            {{ t("settings.investmentPreference.excludedInstruments") }}
          </label>
          <Input
            v-model="excludedInstrumentIds"
            :placeholder="t('settings.investmentPreference.excludedInstrumentsPlaceholder')"
          />
        </div>
        <div>
          <label class="mb-1.5 block text-xs text-muted-foreground">
            {{ t("settings.investmentPreference.excludedCategories") }}
          </label>
          <Input
            v-model="excludedCategories"
            :placeholder="t('settings.investmentPreference.excludedCategoriesPlaceholder')"
          />
        </div>
      </div>

      <div class="flex justify-end">
        <Button size="sm" :disabled="saving" @click="save">
          <Loader2 v-if="saving" class="size-3.5 animate-spin" />
          <span v-else>{{ t("common.save") }}</span>
        </Button>
      </div>
    </div>
  </section>
</template>
