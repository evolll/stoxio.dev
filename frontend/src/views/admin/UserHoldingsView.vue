<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { adminApi } from "@/lib/services";
import type { HoldingLotVo } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { ArrowLeft, Loader2 } from "lucide-vue-next";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const userId = computed(() => Number(route.params.userId));
const items = ref<HoldingLotVo[]>([]);
const loading = ref(false);
const error = ref("");

async function load() {
    loading.value = true;
    error.value = "";
    try {
        items.value = (await adminApi.userHoldings(userId.value)) ?? [];
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

function backToDetail() {
    router.push({ name: "admin-user-detail", params: { userId: userId.value } });
}

onMounted(load);
</script>

<template>
  <div class="space-y-4">
    <Button variant="ghost" size="sm" @click="backToDetail">
      <ArrowLeft class="size-3.5" />
      {{ t("admin.backToUserDetail") }}
    </Button>
    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>
    <div v-else class="space-y-1">
      <div
        v-for="(h, index) in items"
        :key="`${h.instrumentId}:${h.acquiredDate}:${h.quantity}:${h.costPrice}:${index}`"
        class="rounded-md px-3 py-3 transition-colors hover:bg-accent/30"
      >
        <div class="flex items-center gap-2">
          <span class="font-mono text-sm font-medium">{{ h.instrumentId }}</span>
          <Badge variant="secondary" class="text-[10px]">{{ h.currency }}</Badge>
        </div>
        <p class="mt-0.5 text-xs text-muted-foreground">
          {{ t("admin.userDetail.qty") }}: {{ h.quantity }} · {{ t("admin.userDetail.cost") }}: {{ h.costPrice }}
        </p>
        <p class="mt-0.5 text-xs text-muted-foreground">{{ h.acquiredDate }}</p>
      </div>
      <p v-if="!items.length" class="py-8 text-center text-sm text-muted-foreground">--</p>
    </div>
  </div>
</template>
