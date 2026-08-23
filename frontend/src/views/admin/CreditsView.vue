<script setup lang="ts">
import { onMounted, reactive, ref, shallowRef } from "vue";
import { useRoute } from "vue-router";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { Loader2, Search, Save } from "lucide-vue-next";
import { adminApi } from "@/lib/services";
import type { AdminAiCreditPolicy, AiCreditBalance, AiCreditLedgerEntry, AiCreditStrategy } from "@/lib/types";
import CreditStrategyEditor from "@/components/admin/credits/CreditStrategyEditor.vue";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";

const { t, locale } = useI18n();
const route = useRoute();
const policy = reactive<AdminAiCreditPolicy>({
    accountingMode: "DISABLED",
    purchaseEnabled: false,
    refundEnabled: false,
    manualGrantEnabled: false,
    scheduledTaskChargingEnabled: false,
    reservationExpirySeconds: 180,
    lowBalanceCredits: "0.000000",
});
const strategy = shallowRef<AiCreditStrategy>({
    schemaVersion: 1,
    enabled: false,
    offers: [],
    promotions: [],
});
const userIdInput = ref("");
const grantAmount = ref("");
const grantReason = ref("");
const userBalance = shallowRef<AiCreditBalance | null>(null);
const userLedger = ref<AiCreditLedgerEntry[]>([]);
const loading = shallowRef(false);
const savingPolicy = shallowRef(false);
const savingStrategy = shallowRef(false);
const loadingUser = shallowRef(false);
const granting = shallowRef(false);

function assignPolicy(next: AdminAiCreditPolicy) {
    policy.accountingMode = next.accountingMode;
    policy.purchaseEnabled = next.purchaseEnabled;
    policy.refundEnabled = next.refundEnabled;
    policy.manualGrantEnabled = next.manualGrantEnabled;
    policy.scheduledTaskChargingEnabled = next.scheduledTaskChargingEnabled;
    policy.reservationExpirySeconds = next.reservationExpirySeconds;
    policy.lowBalanceCredits = next.lowBalanceCredits;
}

async function load() {
    loading.value = true;
    try {
        const [nextPolicy, nextStrategy] = await Promise.all([adminApi.creditPolicy(), adminApi.creditStrategy()]);
        assignPolicy(nextPolicy);
        strategy.value = nextStrategy;
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("admin.credit.loadFailed"));
    } finally {
        loading.value = false;
    }
}

async function savePolicy() {
    if (savingPolicy.value) {
        return;
    }
    savingPolicy.value = true;
    try {
        const saved = await adminApi.updateCreditPolicy({ ...policy });
        assignPolicy(saved);
        toast.success(t("admin.credit.saved"));
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("admin.credit.saveFailed"));
    } finally {
        savingPolicy.value = false;
    }
}

async function saveStrategy(next: AiCreditStrategy) {
    if (savingStrategy.value) {
        return;
    }
    savingStrategy.value = true;
    try {
        strategy.value = await adminApi.updateCreditStrategy(next);
        toast.success(t("admin.credit.strategySaved"));
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("admin.credit.saveFailed"));
    } finally {
        savingStrategy.value = false;
    }
}

function parseUserId(): number | null {
    const value = Number.parseInt(userIdInput.value.trim(), 10);
    return Number.isSafeInteger(value) && value > 0 ? value : null;
}

async function inspectUser() {
    const userId = parseUserId();
    if (userId == null || loadingUser.value) {
        return;
    }
    loadingUser.value = true;
    try {
        const [balance, page] = await Promise.all([
            adminApi.creditUserBalance(userId),
            adminApi.creditUserLedger(userId),
        ]);
        userBalance.value = balance;
        userLedger.value = page.entries;
    } catch (cause) {
        userBalance.value = null;
        userLedger.value = [];
        toast.error(cause instanceof Error ? cause.message : t("admin.credit.loadFailed"));
    } finally {
        loadingUser.value = false;
    }
}

async function grant() {
    const userId = parseUserId();
    if (userId == null || !grantAmount.value.trim() || !grantReason.value.trim() || granting.value) {
        return;
    }
    granting.value = true;
    try {
        userBalance.value = await adminApi.grantCredit(userId, grantAmount.value.trim(), grantReason.value.trim());
        grantAmount.value = "";
        grantReason.value = "";
        await inspectUser();
        toast.success(t("admin.credit.granted"));
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("admin.credit.grantFailed"));
    } finally {
        granting.value = false;
    }
}

function formatDate(value: string): string {
    return new Intl.DateTimeFormat(locale.value, { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
}

function entryLabel(type: string): string {
    const key = `credits.entryTypes.${type}`;
    const translated = t(key);
    return translated === key ? type : translated;
}

onMounted(async () => {
    await load();
    const rawUserId = route.query.userId;
    const parsedUserId = typeof rawUserId === "string" ? Number(rawUserId) : Number.NaN;
    if (Number.isSafeInteger(parsedUserId) && parsedUserId > 0) {
        userIdInput.value = String(parsedUserId);
        await inspectUser();
    }
});
</script>

<template>
  <div class="mx-auto max-w-6xl space-y-8">
    <div v-if="loading" class="flex justify-center py-10">
      <Loader2 class="size-6 animate-spin text-muted-foreground" />
    </div>

    <template v-else>
      <section class="space-y-4">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 class="text-base font-semibold">{{ t("admin.credit.policyTitle") }}</h2>
            <p class="mt-1 text-sm text-muted-foreground">{{ t("admin.credit.policyHint") }}</p>
          </div>
          <Button size="sm" :disabled="savingPolicy" @click="savePolicy">
            <Loader2 v-if="savingPolicy" class="size-3.5 animate-spin" />
            <Save v-else class="size-3.5" />
            {{ t("common.save") }}
          </Button>
        </div>

        <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.accountingMode") }}</label>
            <Select v-model="policy.accountingMode">
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="DISABLED">{{ t("admin.credit.accountingModes.DISABLED") }}</SelectItem>
                <SelectItem value="OBSERVE">{{ t("admin.credit.accountingModes.OBSERVE") }}</SelectItem>
                <SelectItem value="ENFORCED">{{ t("admin.credit.accountingModes.ENFORCED") }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.reservationExpiry") }}</label>
            <Input v-model.number="policy.reservationExpirySeconds" type="number" min="30" max="3600" step="1" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.credit.lowBalance") }}</label>
            <Input v-model="policy.lowBalanceCredits" inputmode="decimal" />
          </div>
        </div>

        <div class="grid gap-x-6 gap-y-3 text-sm sm:grid-cols-2">
          <label class="flex cursor-pointer items-center gap-2 font-medium">
            <Checkbox v-model="policy.purchaseEnabled" />
            {{ t("admin.credit.purchaseEnabled") }}
          </label>
          <label class="flex cursor-pointer items-center gap-2 font-medium">
            <Checkbox v-model="policy.refundEnabled" />
            {{ t("admin.credit.refundEnabled") }}
          </label>
          <label class="flex cursor-pointer items-center gap-2 font-medium">
            <Checkbox v-model="policy.manualGrantEnabled" />
            {{ t("admin.credit.manualGrantEnabled") }}
          </label>
          <label class="flex cursor-pointer items-center gap-2 font-medium">
            <Checkbox v-model="policy.scheduledTaskChargingEnabled" />
            {{ t("admin.credit.scheduledCharging") }}
          </label>
        </div>
      </section>

      <section class="mt-10 space-y-4">
        <div>
          <h2 class="text-base font-semibold">{{ t("admin.credit.strategyTitle") }}</h2>
          <p class="mt-1 text-sm text-muted-foreground">{{ t("admin.credit.strategyHint") }}</p>
        </div>
        <CreditStrategyEditor :strategy="strategy" :saving="savingStrategy" @save="saveStrategy" />
      </section>

      <section class="mt-10 space-y-4">
        <div>
          <h2 class="text-base font-semibold">{{ t("admin.credit.userTitle") }}</h2>
          <p class="mt-1 text-sm text-muted-foreground">{{ t("admin.credit.userHint") }}</p>
        </div>

        <div class="flex flex-wrap gap-2">
          <Input v-model="userIdInput" class="w-40" inputmode="numeric" :placeholder="t('admin.credit.userId')" />
          <Button variant="outline" :disabled="loadingUser" @click="inspectUser">
            <Loader2 v-if="loadingUser" class="size-3.5 animate-spin" />
            <Search v-else class="size-3.5" />
            {{ t("admin.credit.inspect") }}
          </Button>
        </div>

        <div v-if="userBalance" class="grid gap-6 sm:grid-cols-3">
          <div>
            <p class="text-sm text-muted-foreground">{{ t("credits.available") }}</p>
            <p class="mt-1 text-lg font-semibold tabular-nums">{{ userBalance.availableCredits }}</p>
          </div>
          <div>
            <p class="text-sm text-muted-foreground">{{ t("credits.reserved") }}</p>
            <p class="mt-1 text-lg font-semibold tabular-nums">{{ userBalance.reservedCredits }}</p>
          </div>
          <div>
            <p class="text-sm text-muted-foreground">{{ t("credits.refundable") }}</p>
            <p class="mt-1 text-lg font-semibold tabular-nums">{{ userBalance.refundableCredits }}</p>
          </div>
        </div>

        <div v-if="policy.manualGrantEnabled && userBalance" class="grid gap-3 md:grid-cols-[10rem_minmax(0,1fr)_auto]">
          <Input v-model="grantAmount" inputmode="decimal" :placeholder="t('admin.credit.amount')" />
          <textarea
            v-model="grantReason"
            rows="1"
            class="min-h-9 w-full resize-y rounded-md border border-input bg-transparent px-3 py-2 text-sm outline-none ring-offset-background placeholder:text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
            :placeholder="t('admin.credit.reason')"
          />
          <Button :disabled="granting" @click="grant">
            <Loader2 v-if="granting" class="size-3.5 animate-spin" />
            {{ t("admin.credit.grant") }}
          </Button>
        </div>

        <div v-if="userLedger.length" class="overflow-x-auto">
          <table class="w-full min-w-[38rem] text-left text-sm">
            <thead class="text-muted-foreground">
              <tr>
                <th class="px-2 py-2 font-medium">{{ t("credits.entryType") }}</th>
                <th class="px-2 py-2 font-medium">{{ t("credits.amount") }}</th>
                <th class="px-2 py-2 font-medium">{{ t("credits.description") }}</th>
                <th class="px-2 py-2 font-medium">{{ t("credits.date") }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="entry in userLedger" :key="entry.resourceId" class="border-b border-border/40 last:border-0">
                <td class="px-2 py-2">{{ entryLabel(entry.type) }}</td>
                <td class="px-2 py-2 tabular-nums">{{ entry.amountCredits }}</td>
                <td class="px-2 py-2 text-muted-foreground">{{ entry.description }}</td>
                <td class="whitespace-nowrap px-2 py-2 text-muted-foreground">{{ formatDate(entry.createdAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
