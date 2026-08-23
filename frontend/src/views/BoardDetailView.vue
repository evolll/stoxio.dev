<script setup lang="ts">
// Board detail page — Robinhood-style: hero with latest close + day change, a trend chart built
// from the stored daily series, and the list of member stocks with their live quotes.
import { computed, onMounted, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { marketApi } from "@/lib/services";
import type { BoardDailyPoint, BoardMember, BoardRegion, Candle, Page } from "@/lib/types";
import { formatPercent, trendClass } from "@/lib/format";
import PriceChart from "@/components/PriceChart.vue";
import BoardMemberList from "@/components/board/BoardMemberList.vue";

const props = defineProps<{ boardId: string }>();
const router = useRouter();
const { t } = useI18n();

const daily = ref<BoardDailyPoint[]>([]);
const membersPage = shallowRef<Page<BoardMember> | null>(null);
const loadingDaily = shallowRef(true);
const loadingMembers = shallowRef(true);
let loadToken = 0;
let memberRequest = 0;

// Board name/type are encoded in the canonical id "BOARD_TYPE.slug"; we don't have a name endpoint,
// so the chips that link here pass the name via query, falling back to the slug.
const boardName = computed(() => (router.currentRoute.value.query.name as string) || boardSlug.value);
const boardSlug = computed(() => props.boardId.split(".").slice(1).join(".") || props.boardId);
const boardRegion = computed<BoardRegion>(() => {
    const region = router.currentRoute.value.query.region;
    return region === "US" || region === "HK" || region === "GLOBAL" ? region : "CN";
});

const latest = computed(() => (daily.value.length ? daily.value[daily.value.length - 1] : null));

// Map the daily series to candle-like rows so PriceChart can draw it as an area series.
const chartCandles = computed<Candle[]>(() =>
    daily.value.map((p) => ({
        date: p.date,
        barAt: `${p.date}T00:00:00Z`,
        period: "DAILY",
        open: p.closeValue.amount,
        high: p.closeValue.amount,
        low: p.closeValue.amount,
        close: p.closeValue.amount,
        volume: 0,
        currency: p.closeValue.currency,
    })),
);

function load() {
    const token = ++loadToken;
    daily.value = [];
    membersPage.value = null;
    void loadDaily(token);
    void loadMembers(0);
}

async function loadDaily(token: number) {
    loadingDaily.value = true;
    const result = await marketApi.boardDaily(props.boardId, 180).catch(() => []);
    if (token === loadToken) {
        daily.value = result ?? [];
        loadingDaily.value = false;
    }
}

async function loadMembers(page: number) {
    const token = loadToken;
    const request = ++memberRequest;
    loadingMembers.value = true;
    const result = await marketApi.boardMembers(props.boardId, boardRegion.value, page).catch(() => null);
    if (token === loadToken && request === memberRequest) {
        membersPage.value = result;
        loadingMembers.value = false;
    }
}

function openSymbol(instrumentId: string) {
    router.push({ name: "instrument", params: { instrumentId } });
}

watch([() => props.boardId, boardRegion], load);
onMounted(load);
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div v-if="loadingDaily && loadingMembers" class="space-y-6">
        <div class="mx-auto h-10 w-48 skeleton rounded" />
        <div class="skeleton h-[320px] rounded-xl" />
      </div>

      <template v-else>
        <!-- Hero -->
        <div class="mb-8 text-center">
          <h1 class="font-display text-3xl font-bold tracking-tight text-foreground">{{ boardName }}</h1>
          <p class="mt-1 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
            {{ t("board.section") }} · {{ t(`board.region.${boardRegion}`) }}
          </p>
          <div v-if="latest" class="mt-4 flex items-baseline justify-center gap-3">
            <span class="text-hero text-5xl text-foreground tabular-nums">{{
              latest.closeValue.amount.toFixed(2)
            }}</span>
            <span class="text-xl font-semibold tabular-nums" :class="trendClass(latest.changePercent)">
              {{ formatPercent(latest.changePercent) }}
            </span>
          </div>
        </div>

        <!-- Trend chart -->
        <div v-if="chartCandles.length" class="mb-8">
          <PriceChart :candles="chartCandles" :height="360" />
        </div>
        <div v-else-if="loadingDaily" class="mb-8 skeleton h-[360px] rounded-xl" />
        <p v-else class="mb-8 py-8 text-center text-sm text-muted-foreground">{{ t("board.noTrend") }}</p>

        <BoardMemberList
          :result="membersPage"
          :loading="loadingMembers"
          @open="openSymbol"
          @select-page="loadMembers"
        />
      </template>
    </main>
  </div>
</template>
