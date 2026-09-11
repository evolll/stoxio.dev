<script setup lang="ts">
import {computed, reactive, watch} from "vue";
import {useI18n} from "vue-i18n";
import {toast} from "vue-sonner";
import {Languages, Plus, X} from "lucide-vue-next";
import {APP_LOCALES} from "@/i18n";
import type {AdminAiModelMockConnection, AdminAiModelRequest, AdminAiModelVo} from "@/lib/types";
import {Button} from "@/components/ui/button";
import {Checkbox} from "@/components/ui/checkbox";
import {Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle} from "@/components/ui/dialog";
import {Input} from "@/components/ui/input";

interface LabelEntry {
    locale: string;
    value: string;
}

interface ModelProfileForm {
    labels: LabelEntry[];
    provider: string;
    baseUrl: string;
    apiKey: string;
    modelName: string;
    contextWindow: number;
    maximumOutputTokens: number;
    reasoningEffort: string;
    inputCreditsPer1k: string;
    outputCreditsPer1k: string;
  mock: Omit<AdminAiModelMockConnection, "provider" | "modelName">;
    enabled: boolean;
}

const DEFAULT_MOCK_INPUT_TOKENS = 32;
const DEFAULT_MOCK_OUTPUT_TOKENS = 16;
const DEFAULT_MOCK_RESPONSE_DELAY_MILLIS = 0;
const MAX_MOCK_RESPONSE_TEXT_LENGTH = 20000;
const MAX_MOCK_RESPONSE_DELAY_MILLIS = 60000;

const props = defineProps<{
    open: boolean;
    model: AdminAiModelVo | null;
    saving: boolean;
}>();

const emit = defineEmits<{
    close: [];
    save: [request: AdminAiModelRequest];
}>();

const { t } = useI18n();

const form = reactive<ModelProfileForm>(emptyForm());
const isEditing = computed(() => props.model !== null);
const isMockProvider = computed(() => form.provider.trim().toLowerCase() === "mock");
const title = computed(() => (isEditing.value ? t("admin.edit") : t("admin.modelsNew")));

function emptyForm(): ModelProfileForm {
    return {
        labels: APP_LOCALES.map((locale) => ({ locale, value: "" })),
        provider: "openai",
        baseUrl: "",
        apiKey: "",
        modelName: "",
        contextWindow: 128000,
        maximumOutputTokens: 4096,
        reasoningEffort: "",
        inputCreditsPer1k: "0.000000",
        outputCreditsPer1k: "0.000000",
      mock: {
        inputTokens: DEFAULT_MOCK_INPUT_TOKENS,
        outputTokens: DEFAULT_MOCK_OUTPUT_TOKENS,
        responseText: "",
        responseDelayMillis: DEFAULT_MOCK_RESPONSE_DELAY_MILLIS,
      },
        enabled: false,
    };
}

function resetForm(model: AdminAiModelVo | null) {
    const next = model ? formFor(model) : emptyForm();
    form.labels = next.labels;
    form.provider = next.provider;
    form.baseUrl = next.baseUrl;
    form.apiKey = next.apiKey;
    form.modelName = next.modelName;
    form.contextWindow = next.contextWindow;
    form.maximumOutputTokens = next.maximumOutputTokens;
    form.reasoningEffort = next.reasoningEffort;
    form.inputCreditsPer1k = next.inputCreditsPer1k;
    form.outputCreditsPer1k = next.outputCreditsPer1k;
  form.mock = next.mock;
    form.enabled = next.enabled;
}

function labelEntriesFor(labels: Record<string, string>): LabelEntry[] {
    const entries = new Map<string, string>();
    for (const locale of APP_LOCALES) {
        entries.set(locale, labels[locale] ?? "");
    }
    for (const [locale, value] of Object.entries(labels)) {
        entries.set(locale, value);
    }
    return Array.from(entries, ([locale, value]) => ({ locale, value }));
}

function formFor(model: AdminAiModelVo): ModelProfileForm {
  const connection = model.connection;
  const mock = "inputTokens" in connection ? connection : null;
    return {
        labels: labelEntriesFor(model.labels),
      provider: connection.provider,
      baseUrl: "baseUrl" in connection ? connection.baseUrl : "",
        apiKey: "",
      modelName: connection.modelName,
        contextWindow: model.execution.contextWindow,
        maximumOutputTokens: model.execution.maximumOutputTokens,
        reasoningEffort: model.execution.reasoningEffort ?? "",
        inputCreditsPer1k: model.pricing.inputCreditsPer1k,
        outputCreditsPer1k: model.pricing.outputCreditsPer1k,
      mock: {
        inputTokens: mock?.inputTokens ?? DEFAULT_MOCK_INPUT_TOKENS,
        outputTokens: mock?.outputTokens ?? DEFAULT_MOCK_OUTPUT_TOKENS,
        responseText: mock?.responseText ?? "",
        responseDelayMillis: mock?.responseDelayMillis ?? DEFAULT_MOCK_RESPONSE_DELAY_MILLIS,
      },
        enabled: model.enabled,
    };
}

watch(
    () => props.open,
    (open) => {
        if (open) {
            resetForm(props.model);
        }
    },
);

watch(
    () => props.model,
    (model) => {
        if (props.open) {
            resetForm(model);
        }
    },
);

function close() {
    if (!props.saving) {
        emit("close");
    }
}

function localeLabel(locale: string): string {
    const labels: Record<string, string> = {
        "zh-Hans": t("admin.modelsLocaleZhHans"),
        en: t("admin.modelsLocaleEn"),
    };
    return labels[locale] ?? locale;
}

function addLabel() {
    form.labels.push({ locale: "", value: "" });
}

function removeLabel(entry: LabelEntry) {
    form.labels = form.labels.filter((candidate) => candidate !== entry);
}

function submit() {
    const labels = labelsForRequest();
    if (!labels || !isValid()) {
        toast.error(t("admin.modelsValidationFailed"));
        return;
    }
  const provider = isMockProvider.value ? "mock" : form.provider.trim();
  const connection: AdminAiModelRequest["connection"] = isMockProvider.value
    ? {
      provider: "mock",
      modelName: form.modelName.trim(),
      ...form.mock,
      responseText: form.mock.responseText || null,
    }
    : {
      provider,
      baseUrl: form.baseUrl.trim(),
      apiKey: form.apiKey.trim() || undefined,
      modelName: form.modelName.trim(),
    };
  emit("save", {
    labels,
    connection,
        execution: {
            contextWindow: form.contextWindow,
            maximumOutputTokens: form.maximumOutputTokens,
            reasoningEffort: form.reasoningEffort.trim() || null,
        },
        pricing: {
            inputCreditsPer1k: form.inputCreditsPer1k.trim(),
            outputCreditsPer1k: form.outputCreditsPer1k.trim(),
        },
        enabled: isEditing.value && form.enabled,
    });
}

function labelsForRequest(): Record<string, string> | null {
    const labels: Record<string, string> = {};
    for (const entry of form.labels) {
        const locale = entry.locale.trim();
        const value = entry.value.trim();
        if (!locale || !value || Object.hasOwn(labels, locale)) {
            return null;
        }
        labels[locale] = value;
    }
    return Object.keys(labels).length > 0 ? labels : null;
}

function isValid(): boolean {
  const mockValid =
    !isMockProvider.value ||
    (Number.isInteger(form.mock.inputTokens) &&
      form.mock.inputTokens >= 0 &&
      Number.isInteger(form.mock.outputTokens) &&
      form.mock.outputTokens >= 0 &&
      Number.isInteger(form.mock.responseDelayMillis) &&
      form.mock.responseDelayMillis >= 0 &&
      form.mock.responseDelayMillis <= MAX_MOCK_RESPONSE_DELAY_MILLIS &&
      (form.mock.responseText ?? "").length <= MAX_MOCK_RESPONSE_TEXT_LENGTH);
    return (
        Boolean(form.provider.trim()) &&
        (isMockProvider.value || Boolean(form.baseUrl.trim())) &&
        Boolean(form.modelName.trim()) &&
        Number.isFinite(form.contextWindow) &&
        form.contextWindow > 0 &&
        Number.isFinite(form.maximumOutputTokens) &&
        form.maximumOutputTokens > 0 &&
        form.maximumOutputTokens < form.contextWindow &&
        isNonNegativeCredit(form.inputCreditsPer1k) &&
        isNonNegativeCredit(form.outputCreditsPer1k) &&
        mockValid
    );
}

function isNonNegativeCredit(value: string): boolean {
    const text = value.trim();
    let decimalPoint = false;
    let digits = 0;
    let fractionalDigits = 0;
    for (const character of text) {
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
    <DialogContent
      class="max-h-[calc(100dvh-1rem)] w-[calc(100%-1rem)] max-w-3xl overflow-y-auto p-4 sm:max-h-[calc(100dvh-2rem)] sm:w-full sm:p-6"
    >
      <DialogHeader>
        <DialogTitle>{{ title }}</DialogTitle>
      </DialogHeader>

      <form class="space-y-5" @submit.prevent="submit">
        <section class="space-y-3">
          <div>
            <div class="text-sm font-medium text-foreground">{{ t("admin.modelsDisplayName") }}</div>
            <p class="mt-1 text-xs text-muted-foreground">{{ t("admin.modelsDisplayNameHint") }}</p>
          </div>
          <div class="space-y-3">
            <div
              v-for="(label, index) in form.labels"
              :key="index"
              class="grid gap-2 sm:grid-cols-[10rem_minmax(0,1fr)_auto] sm:items-center"
            >
              <div
                class="flex h-9 items-center gap-2 rounded-md border border-border/60 bg-muted/20 px-3 text-sm text-muted-foreground"
              >
                <Languages class="size-4 shrink-0" />
                <Input
                  v-model="label.locale"
                  class="h-7 border-0 bg-transparent px-0 focus-visible:ring-0"
                  :aria-label="t('admin.modelsLocaleCode')"
                />
              </div>
              <Input
                v-model="label.value"
                :aria-label="localeLabel(label.locale)"
                :placeholder="t('admin.modelsDisplayNamePlaceholder')"
              />
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                class="size-9"
                :aria-label="t('admin.modelsRemoveLocale')"
                :disabled="form.labels.length <= 1"
                @click="removeLabel(label)"
              >
                <X class="size-3.5" />
              </Button>
            </div>
            <Button type="button" variant="outline" size="sm" @click="addLabel">
              <Plus class="size-3.5" />
              {{ t("admin.modelsAddLocale") }}
            </Button>
          </div>
        </section>

        <section class="grid gap-3 sm:grid-cols-2">
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsProvider") }}</label>
            <Input v-model="form.provider" class="mt-1" />
            <p class="mt-1 text-xs text-muted-foreground">{{ t("admin.modelsProviderHint") }}</p>
          </div>
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsModelName") }}</label>
            <Input v-model="form.modelName" class="mt-1" />
          </div>
          <div v-if="!isMockProvider" class="sm:col-span-2">
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsBaseUrl") }}</label>
            <Input v-model="form.baseUrl" class="mt-1" type="url" />
          </div>
          <div v-if="!isMockProvider" class="sm:col-span-2">
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsApiKey") }}</label>
            <Input
              v-model="form.apiKey"
              class="mt-1"
              type="password"
              autocomplete="new-password"
              :placeholder="isEditing ? t('admin.modelsApiKeyUnchanged') : undefined"
            />
          </div>
        </section>

        <section class="grid gap-3 sm:grid-cols-2">
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsContextWindow") }}</label>
            <Input v-model.number="form.contextWindow" class="mt-1" type="number" min="1" step="1" />
          </div>
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsMaximumOutputTokens") }}</label>
            <Input v-model.number="form.maximumOutputTokens" class="mt-1" type="number" min="1" step="1" />
          </div>
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsReasoningEffort") }}</label>
            <Input v-model="form.reasoningEffort" class="mt-1" :placeholder="t('admin.modelsProviderDefault')" />
          </div>
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsInputCredit") }}</label>
            <Input v-model="form.inputCreditsPer1k" class="mt-1" inputmode="decimal" />
          </div>
          <div>
            <label class="text-sm font-medium text-foreground">{{ t("admin.modelsOutputCredit") }}</label>
            <Input v-model="form.outputCreditsPer1k" class="mt-1" inputmode="decimal" />
          </div>
          <p class="text-xs text-muted-foreground sm:col-span-2">{{ t("admin.modelsPricingHint") }}</p>
        </section>

        <section v-if="isMockProvider" class="space-y-3 rounded-lg border border-border/60 p-3">
          <div>
            <div class="text-sm font-medium text-foreground">{{ t("admin.modelsMockTitle") }}</div>
            <p class="mt-1 text-xs text-muted-foreground">{{ t("admin.modelsMockHint") }}</p>
          </div>
          <div class="grid gap-3 sm:grid-cols-3">
            <div>
              <label class="text-sm font-medium text-foreground">{{ t("admin.modelsMockInputTokens") }}</label>
              <Input v-model.number="form.mock.inputTokens" class="mt-1" type="number" min="0" step="1"/>
            </div>
            <div>
              <label class="text-sm font-medium text-foreground">{{ t("admin.modelsMockOutputTokens") }}</label>
              <Input v-model.number="form.mock.outputTokens" class="mt-1" type="number" min="0" step="1"/>
            </div>
            <div>
              <label class="text-sm font-medium text-foreground">{{ t("admin.modelsMockResponseDelay") }}</label>
              <Input
                v-model.number="form.mock.responseDelayMillis"
                class="mt-1"
                type="number"
                min="0"
                :max="MAX_MOCK_RESPONSE_DELAY_MILLIS"
                step="1"
              />
            </div>
            <div class="sm:col-span-3">
              <label class="text-sm font-medium text-foreground">{{ t("admin.modelsMockResponseText") }}</label>
              <textarea
                v-model="form.mock.responseText"
                class="mt-1 flex min-h-24 w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground outline-none placeholder:text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring/50"
                :placeholder="t('admin.modelsMockResponseTextPlaceholder')"
                :maxlength="MAX_MOCK_RESPONSE_TEXT_LENGTH"
                rows="4"
              />
            </div>
          </div>
        </section>

        <label v-if="isEditing" class="flex items-center gap-2 text-sm text-foreground">
          <Checkbox v-model="form.enabled" />
          {{ t("admin.announcement.fieldEnabled") }}
        </label>

        <DialogFooter>
          <Button type="button" variant="outline" :disabled="saving" @click="close">
            {{ t("common.cancel") }}
          </Button>
          <Button type="submit" :disabled="saving">
            {{ saving ? t("common.loading") : t("admin.save") }}
          </Button>
        </DialogFooter>
      </form>
    </DialogContent>
  </Dialog>
</template>
