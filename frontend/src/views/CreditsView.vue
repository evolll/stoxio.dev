<script setup lang="ts">
import { onMounted, ref, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { Loader2, RefreshCw } from "lucide-vue-next";
import { creditApi } from "@/lib/services";
import type { AiCreditLedgerEntry, AiCreditOffer, AiCreditUserOverview } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";

const { t, locale } = useI18n();
const overview = shallowRef<AiCreditUserOverview | null>(null);
const offers = ref<AiCreditOffer[]>([]);
const entries = ref<AiCreditLedgerEntry[]>([]);
const nextCursor = shallowRef<string | null>(null);
const loading = shallowRef(false);
const loadingMore = shallowRef(false);
const error = shallowRef("");

async function load() {
    loading.value = true;
    error.value = "";
    try {
        const [account, availableOffers, page] = await Promise.all([
            creditApi.overview(),
            creditApi.offers(),
            creditApi.ledger(),
        ]);
        overview.value = account;
        offers.value = availableOffers;
        entries.value = page.entries;
        nextCursor.value = page.nextCursor;
    } catch (cause) {
        error.value = cause instanceof Error ? cause.message : t("credits.loadFailed");
    } finally {
        loading.value = false;
    }
}

async function loadMore() {
    if (!nextCursor.value || loadingMore.value) {
        return;
    }
    loadingMore.value = true;
    try {
        const page = await creditApi.ledger(nextCursor.value);
        entries.value = entries.value.concat(page.entries);
        nextCursor.value = page.nextCursor;
    } catch {
        error.value = t("credits.loadFailed");
    } finally {
        loadingMore.value = false;
    }
}

function formatDate(value: string): string {
    return new Intl.DateTimeFormat(locale.value, {
        dateStyle: "medium",
        timeStyle: "short",
    }).format(new Date(value));
}

function entryLabel(entry: AiCreditLedgerEntry): string {
    const key = `credits.entryTypes.${entry.type}`;
    const translated = t(key);
    return translated === key ? entry.type : translated;
}

function entryDescription(entry: AiCreditLedgerEntry): string {
    if (entry.type === "MANUAL_GRANT") {
        return t("credits.manualGrantDescription");
    }
    return entry.description;
}

function offerTypeLabel(type: string): string {
    const key = `credits.offerTypes.${type}`;
    const translated = t(key);
    return translated === key ? type : translated;
}

onMounted(load);
</script>

<template>
  <div class="mx-auto max-w-5xl px-4 py-6 sm:px-6 sm:py-8">
    <header class="flex flex-wrap items-start justify-between gap-3">
      <div>
        <h1 class="text-xl font-semibold tracking-tight">{{ t("credits.title") }}</h1>
        <p class="mt-1 text-sm text-muted-foreground">{{ t("credits.subtitle") }}</p>
      </div>
      <Button variant="outline" size="sm" :disabled="loading" @click="load">
        <Loader2 v-if="loading" class="size-3.5 animate-spin" />
        <RefreshCw v-else class="size-3.5" />
        {{ t("common.refresh") }}
      </Button>
    </header>

    <p v-if="error" class="mt-4 text-sm text-destructive">{{ error }}</p>
    <div v-if="loading && !overview" class="flex justify-center py-16">
      <Loader2 class="size-6 animate-spin text-muted-foreground" />
    </div>

    <template v-else-if="overview">
      <section class="mt-8 grid gap-8 sm:grid-cols-3">
        <div>
          <p class="text-sm text-muted-foreground">{{ t("credits.available") }}</p>
          <p class="mt-1.5 text-2xl font-semibold tabular-nums">{{ overview.balance.availableCredits }}</p>
        </div>
        <div>
          <p class="text-sm text-muted-foreground">{{ t("credits.reserved") }}</p>
          <p class="mt-1.5 text-2xl font-semibold tabular-nums">{{ overview.balance.reservedCredits }}</p>
        </div>
        <div>
          <p class="text-sm text-muted-foreground">{{ t("credits.refundable") }}</p>
          <p class="mt-1.5 text-2xl font-semibold tabular-nums">{{ overview.balance.refundableCredits }}</p>
        </div>
      </section>

      <section class="mt-10 space-y-3">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 class="text-base font-semibold">{{ t("credits.offersTitle") }}</h2>
            <p class="mt-1 text-sm text-muted-foreground">{{ t("credits.offersHint") }}</p>
          </div>
          <Badge v-if="overview.purchaseEnabled" variant="secondary">{{ t("credits.purchaseEnabled") }}</Badge>
          <Badge v-else variant="outline">{{ t("credits.purchaseUnavailable") }}</Badge>
        </div>
        <div v-if="offers.length" class="space-y-1">
          <div
            v-for="offer in offers"
            :key="offer.resourceId"
            class="flex flex-wrap items-center gap-x-4 gap-y-2 rounded-lg px-3 py-2.5 transition-colors hover:bg-muted/40"
          >
            <Badge variant="secondary" class="text-xs">{{ offerTypeLabel(offer.type) }}</Badge>
            <span class="text-sm font-medium tabular-nums">{{ offer.priceAmount }} {{ offer.priceCurrency }}</span>
            <span class="text-sm text-muted-foreground">
              {{ t("credits.offerCredits", { credits: offer.baseCredits }) }}
            </span>
            <span v-if="offer.validityDays != null" class="text-xs text-muted-foreground">
              {{ t("credits.offerValidity", { days: offer.validityDays }) }}
            </span>
          </div>
        </div>
        <p v-else class="text-sm text-muted-foreground">{{ t("credits.noOffers") }}</p>
      </section>

      <section class="mt-10 space-y-3">
        <div class="flex items-center justify-between gap-2">
          <h2 class="text-base font-semibold">{{ t("credits.ledgerTitle") }}</h2>
          <span class="text-xs text-muted-foreground">{{ t("credits.sixDecimals") }}</span>
        </div>
        <div v-if="entries.length" class="overflow-x-auto">
          <table class="w-full min-w-[42rem] text-left text-sm">
            <thead class="text-muted-foreground">
              <tr>
                <th class="px-2 py-2 font-medium">{{ t("credits.entryType") }}</th>
                <th class="px-2 py-2 font-medium">{{ t("credits.amount") }}</th>
                <th class="px-2 py-2 font-medium">{{ t("credits.description") }}</th>
                <th class="px-2 py-2 font-medium">{{ t("credits.date") }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="entry in entries" :key="entry.resourceId" class="border-b border-border/40 last:border-0">
                <td class="px-2 py-2.5">{{ entryLabel(entry) }}</td>
                <td
                  class="px-2 py-2.5 font-medium tabular-nums"
                  :class="
                    entry.amountCredits.startsWith('-') ? 'text-destructive' : 'text-emerald-600 dark:text-emerald-400'
                  "
                >
                  {{ entry.amountCredits }}
                </td>
                <td class="max-w-[20rem] truncate px-2 py-2.5 text-muted-foreground">{{ entryDescription(entry) }}</td>
                <td class="whitespace-nowrap px-2 py-2.5 text-muted-foreground">{{ formatDate(entry.createdAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="text-sm text-muted-foreground">{{ t("credits.noLedger") }}</p>
        <div v-if="nextCursor" class="flex justify-center pt-2">
          <Button variant="outline" size="sm" :disabled="loadingMore" @click="loadMore">
            <Loader2 v-if="loadingMore" class="size-3.5 animate-spin" />
            {{ t("credits.loadMore") }}
          </Button>
        </div>
      </section>
    </template>
  </div>
</template>
