<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { FileText, Loader2, Plus, Save } from "lucide-vue-next";
import { adminApi } from "@/lib/services";
import type { LegalDocumentDetailVo, LegalDocumentBundleVo, LegalDocumentUpdateRequest } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";

interface TranslationDraft {
    title: string;
    summary: string;
    content: string;
    published: boolean;
}

const { t, locale } = useI18n();
const documents = ref<LegalDocumentBundleVo[]>([]);
const selectedKey = ref<string | null>(null);
const loading = ref(false);
const saving = ref(false);
const error = ref("");
const drafts = ref<Record<string, TranslationDraft>>({});
const selectedLanguage = ref("");
const requiredForRegistration = ref(false);
const languageDialogOpen = ref(false);
const newLanguage = reactive({ language: "", title: "" });
const publicationPlaceholder = "[TO BE COMPLETED BEFORE PUBLICATION]";

const selectedDocument = computed(() => documents.value.find((document) => document.key === selectedKey.value) ?? null);
const draft = computed(() => (selectedLanguage.value ? (drafts.value[selectedLanguage.value] ?? null) : null));
const hasPublicationPlaceholder = computed(() =>
    Object.values(drafts.value).some((translation) => translation.content.includes(publicationPlaceholder)),
);
const canSave = computed(
    () =>
        Boolean(selectedDocument.value) &&
        Object.values(drafts.value).length > 0 &&
        Object.values(drafts.value).every(
            (translation) => translation.title.trim().length > 0 && translation.content.trim().length > 0,
        ),
);

function setDraft(document: LegalDocumentBundleVo | null) {
    const next: Record<string, TranslationDraft> = {};
    for (const translation of document?.translations ?? []) {
        next[translation.language] = {
            title: translation.title,
            summary: translation.summary,
            content: translation.content,
            published: translation.published,
        };
    }
    drafts.value = next;
    requiredForRegistration.value = document?.requiredForRegistration ?? false;
    const preferred = locale.value;
    const fallback = document?.translations[0]?.language ?? "";
    selectedLanguage.value = preferred in next ? preferred : fallback;
}

function selectDocument(document: LegalDocumentBundleVo) {
    selectedKey.value = document.key;
    setDraft(document);
}

async function load() {
    loading.value = true;
    error.value = "";
    try {
        documents.value = await adminApi.legalDocuments();
        const selected =
            documents.value.find((document) => document.key === selectedKey.value) ?? documents.value[0] ?? null;
        selectedKey.value = selected?.key ?? null;
        setDraft(selected);
    } catch (cause) {
        error.value = cause instanceof Error ? cause.message : t("admin.legal.loadFailed");
    } finally {
        loading.value = false;
    }
}

async function save() {
    const document = selectedDocument.value;
    if (!document || saving.value || !canSave.value) {
        return;
    }
    saving.value = true;
    try {
        const request: LegalDocumentUpdateRequest = {
            requiredForRegistration: requiredForRegistration.value,
            translations: document.translations.map((translation) => ({
                language: translation.language,
                ...drafts.value[translation.language],
            })),
        };
        const updated = await adminApi.updateLegalDocument(document.key, request);
        documents.value = documents.value.map((item) => (item.key === updated.key ? updated : item));
        setDraft(updated);
        toast.success(t("admin.legal.saved"));
    } catch (cause) {
        toast.error(cause instanceof Error ? cause.message : t("admin.legal.saveFailed"));
    } finally {
        saving.value = false;
    }
}

function titleFor(document: LegalDocumentBundleVo): string {
    return (
        document.translations.find((translation) => translation.language === locale.value)?.title ??
        document.translations[0]?.title ??
        document.key
    );
}

function languageLabel(language: string): string {
    const labels: Record<string, string> = {
        "zh-Hans": t("admin.legal.languages.zhHans"),
        en: t("admin.legal.languages.en"),
    };
    return labels[language] ?? language;
}

function openAddLanguage() {
    newLanguage.language = "";
    newLanguage.title = "";
    languageDialogOpen.value = true;
}

function addLanguage() {
    const document = selectedDocument.value;
    const language = newLanguage.language.trim();
    const title = newLanguage.title.trim();
    if (
        !document ||
        !language ||
        !title ||
        document.translations.some((translation) => translation.language === language)
    ) {
        return;
    }
    const translation: LegalDocumentDetailVo = {
        key: document.key,
        language,
        title,
        summary: "",
        content: "",
        published: false,
        requiredForRegistration: document.requiredForRegistration,
    };
    documents.value = documents.value.map((item) =>
        item.key === document.key ? { ...item, translations: [...item.translations, translation] } : item,
    );
    drafts.value[language] = { title, summary: "", content: "", published: false };
    selectedLanguage.value = language;
    languageDialogOpen.value = false;
}

onMounted(load);
</script>

<template>
  <div class="mx-auto grid max-w-6xl gap-5 lg:grid-cols-[17rem_minmax(0,1fr)]">
    <aside class="min-w-0 lg:border-r lg:border-border/60 lg:pr-4">
      <div class="py-2">
        <p class="text-base font-semibold">{{ t("admin.legal.title") }}</p>
        <p class="mt-1 text-sm text-muted-foreground">{{ t("admin.legal.hint") }}</p>
      </div>
      <div v-if="loading" class="flex justify-center py-8">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <div v-else class="space-y-1">
        <button
          v-for="document in documents"
          :key="document.key"
          type="button"
          class="row-hover w-full rounded-md px-3 py-2.5 text-left"
          :class="selectedKey === document.key ? 'bg-accent text-accent-foreground' : ''"
          @click="selectDocument(document)"
        >
          <span class="flex items-start gap-2">
            <FileText class="mt-0.5 size-4 shrink-0" />
            <span class="min-w-0 flex-1">
              <span class="block truncate text-sm font-medium">{{ titleFor(document) }}</span>
              <span class="mt-1 flex flex-wrap gap-1">
                <Badge
                  v-if="document.translations.some((translation) => translation.published)"
                  variant="secondary"
                  class="text-[10px]"
                >
                  {{ t("admin.legal.published") }}
                </Badge>
                <Badge v-if="document.requiredForRegistration" variant="outline" class="text-[10px]">
                  {{ t("admin.legal.registrationRequired") }}
                </Badge>
              </span>
            </span>
          </span>
        </button>
      </div>
    </aside>

    <section class="min-w-0 space-y-4">
      <div v-if="loading" class="flex justify-center py-16">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <div v-else-if="selectedDocument" class="space-y-4">
        <div class="flex flex-wrap items-center gap-3">
          <div class="min-w-0 flex-1">
            <h2 class="text-lg font-semibold tracking-tight">{{ t("admin.legal.editorTitle") }}</h2>
            <p class="mt-1 text-sm text-muted-foreground">{{ t("admin.legal.fileHint") }}</p>
          </div>
          <Button size="sm" :disabled="saving || !canSave" @click="save">
            <Loader2 v-if="saving" class="size-3.5 animate-spin" />
            <Save v-else class="size-3.5" />
            {{ t("admin.legal.saveAll") }}
          </Button>
        </div>

        <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
        <p v-if="hasPublicationPlaceholder" class="text-sm text-amber-700 dark:text-amber-400">
          {{ t("admin.legal.publicationPlaceholderWarning") }}
        </p>

        <label class="flex w-fit cursor-pointer items-center gap-2 text-sm font-medium">
          <Checkbox v-model="requiredForRegistration" />
          {{ t("admin.legal.registrationRequired") }}
        </label>

        <Tabs v-model="selectedLanguage">
          <TabsList class="flex-wrap">
            <TabsTrigger
              v-for="translation in selectedDocument.translations"
              :key="translation.language"
              :value="translation.language"
            >
              {{ languageLabel(translation.language) }}
            </TabsTrigger>
            <Button type="button" variant="ghost" size="sm" class="ml-auto" @click="openAddLanguage">
              <Plus class="size-3.5" />
              {{ t("admin.legal.addLanguage") }}
            </Button>
          </TabsList>

          <TabsContent
            v-for="translation in selectedDocument.translations"
            :key="translation.language"
            :value="translation.language"
          >
            <div v-if="draft" class="space-y-4">
              <div class="grid gap-4 sm:grid-cols-2">
                <div class="space-y-1.5">
                  <label :for="`legal-title-${translation.language}`" class="text-sm font-medium">
                    {{ t("admin.legal.documentTitle") }}
                  </label>
                  <Input :id="`legal-title-${translation.language}`" v-model="draft.title" />
                </div>
                <div class="space-y-1.5">
                  <label :for="`legal-summary-${translation.language}`" class="text-sm font-medium">
                    {{ t("admin.legal.summary") }}
                  </label>
                  <Input :id="`legal-summary-${translation.language}`" v-model="draft.summary" />
                </div>
              </div>

              <label class="flex w-fit cursor-pointer items-center gap-2 text-sm font-medium">
                <Checkbox v-model="draft.published" />
                {{ t("admin.legal.published") }}
              </label>

              <div class="space-y-1.5">
                <label :for="`legal-content-${translation.language}`" class="text-sm font-medium">
                  {{ t("admin.legal.content") }}
                </label>
                <textarea
                  :id="`legal-content-${translation.language}`"
                  v-model="draft.content"
                  class="min-h-[32rem] w-full resize-y rounded-md border border-input bg-transparent px-3 py-2 font-mono text-sm leading-6 outline-none ring-offset-background placeholder:text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
                  spellcheck="false"
                />
              </div>
            </div>
          </TabsContent>
        </Tabs>
      </div>
      <div v-else class="py-16 text-center text-sm text-muted-foreground">{{ t("admin.legal.empty") }}</div>
    </section>

    <Dialog v-model:open="languageDialogOpen">
      <DialogContent class="max-w-md">
        <DialogHeader>
          <DialogTitle>{{ t("admin.legal.addLanguageTitle") }}</DialogTitle>
        </DialogHeader>
        <div class="space-y-3">
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.legal.languageCode") }}</label>
            <Input v-model="newLanguage.language" :placeholder="t('admin.legal.languageCodePlaceholder')" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.legal.documentTitle") }}</label>
            <Input v-model="newLanguage.title" />
          </div>
        </div>
        <DialogFooter>
          <Button variant="outline" @click="languageDialogOpen = false">{{ t("common.cancel") }}</Button>
          <Button :disabled="!newLanguage.language.trim() || !newLanguage.title.trim()" @click="addLanguage">
            {{ t("admin.legal.addLanguage") }}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  </div>
</template>
