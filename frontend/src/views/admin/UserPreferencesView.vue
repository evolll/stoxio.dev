<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { adminApi } from "@/lib/services";
import type { UserPreferenceVo } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { ArrowLeft, Loader2 } from "lucide-vue-next";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const userId = computed(() => Number(route.params.userId));
const items = ref<UserPreferenceVo[]>([]);
const loading = ref(false);
const error = ref("");

async function load() {
    loading.value = true;
    error.value = "";
    try {
        items.value = (await adminApi.userPreferences(userId.value)) ?? [];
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
      <div v-for="item in items" :key="item.key" class="rounded-md px-3 py-3 transition-colors hover:bg-accent/30">
        <div class="flex flex-wrap items-baseline gap-2">
          <code class="text-sm font-medium">{{ item.key }}</code>
          <span class="text-sm text-muted-foreground">{{ item.value }}</span>
        </div>
      </div>
      <p v-if="!items.length" class="py-8 text-center text-sm text-muted-foreground">
        {{ t("admin.userPreferencesEmpty") }}
      </p>
    </div>
  </div>
</template>
