<script setup lang="ts">
import { onMounted, shallowRef, watch } from "vue";
import { useRoute } from "vue-router";
import { useI18n } from "vue-i18n";
import { ArrowLeft, Languages, Loader2 } from "lucide-vue-next";
import type { AcceptableValue } from "reka-ui";
import { legalApi } from "@/lib/services";
import type { LegalDocumentDetailVo } from "@/lib/types";
import { usePrefsStore } from "@/stores/prefs";
import MarkdownText from "@/components/MarkdownText.vue";
import { Button } from "@/components/ui/button";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";

const route = useRoute();
const { t, locale } = useI18n();
const prefs = usePrefsStore();

const languageOptions = [
    { value: "zh-Hans", labelKey: "legal.languages.zhHans" },
    { value: "en", labelKey: "legal.languages.en" },
] as const;

function switchLanguage(value: AcceptableValue) {
    const language = typeof value === "string" ? value : "";
    if (language === "zh-Hans" || language === "en") {
        prefs.setLocale(language);
    }
}
const document = shallowRef<LegalDocumentDetailVo | null>(null);
const loading = shallowRef(false);
const missing = shallowRef(false);

async function load() {
    const documentKey = String(route.params.documentKey ?? "");
    if (!documentKey) {
        missing.value = true;
        return;
    }
    loading.value = true;
    missing.value = false;
    try {
        document.value = await legalApi.document(documentKey, locale.value);
    } catch {
        document.value = null;
        missing.value = true;
    } finally {
        loading.value = false;
    }
}

function goBack() {
    window.close();
    if (window.history.length > 1) {
        window.history.back();
    }
}

watch([() => route.params.documentKey, locale], load);
onMounted(load);
</script>

<template>
  <main class="mx-auto min-h-dvh w-full max-w-3xl px-4 py-8 sm:px-6 sm:py-12">
    <div class="mb-8 flex items-center justify-between gap-3 border-b border-border/60 pb-4">
      <RouterLink :to="{ name: 'login' }" class="flex items-center gap-2 font-semibold tracking-tight">
        <img src="/logo-icon.svg" alt="Stoxio" class="size-7" />
        <span>Stoxio</span>
      </RouterLink>
      <div class="flex items-center gap-2">
        <Select :model-value="locale" @update:model-value="switchLanguage">
          <SelectTrigger class="h-8 w-36 gap-1.5 text-xs">
            <Languages class="size-3.5 shrink-0 text-muted-foreground" />
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem v-for="option in languageOptions" :key="option.value" :value="option.value">
              {{ t(option.labelKey) }}
            </SelectItem>
          </SelectContent>
        </Select>
        <Button variant="ghost" size="sm" @click="goBack">
          <ArrowLeft class="size-4" />
          {{ t("legal.back") }}
        </Button>
      </div>
    </div>

    <div v-if="loading" class="flex justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>
    <div v-else-if="document" class="space-y-5">
      <div>
        <h1 class="text-2xl font-semibold tracking-tight">{{ document.title }}</h1>
        <p v-if="document.summary" class="mt-2 text-sm text-muted-foreground">{{ document.summary }}</p>
      </div>
      <MarkdownText :source="document.content" />
    </div>
    <div v-else-if="missing" class="py-16 text-center">
      <p class="text-base font-medium">{{ t("legal.unavailable") }}</p>
      <p class="mt-2 text-sm text-muted-foreground">{{ t("legal.unavailableHint") }}</p>
    </div>
  </main>
</template>
