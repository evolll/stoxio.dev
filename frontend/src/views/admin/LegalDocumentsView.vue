<script setup lang="ts">
import {computed, onMounted, reactive, shallowRef, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {FileText, Loader2, Save} from 'lucide-vue-next'
import {adminApi} from '@/lib/services'
import type {LegalDocumentDetailVo, LegalDocumentUpdateRequest} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Button} from '@/components/ui/button'
import {Checkbox} from '@/components/ui/checkbox'
import {Input} from '@/components/ui/input'

const { t } = useI18n()
const languages = [
  { value: 'zh-Hans', label: '简体中文' },
  { value: 'en', label: 'English' },
]
const language = shallowRef('zh-Hans')
const documents = shallowRef<LegalDocumentDetailVo[]>([])
const selectedKey = shallowRef<string | null>(null)
const loading = shallowRef(false)
const saving = shallowRef(false)
const error = shallowRef('')
const publicationPlaceholder = '[TO BE COMPLETED BEFORE PUBLICATION]'
const draft = reactive<LegalDocumentUpdateRequest>({
  title: '',
  summary: '',
  content: '',
  published: false,
  requiredForRegistration: false,
})

const selectedDocument = computed(() =>
  documents.value.find((document) => document.key === selectedKey.value) ?? null,
)
const hasPublicationPlaceholder = computed(() => draft.content.includes(publicationPlaceholder))

function setDraft(document: LegalDocumentDetailVo | null) {
  draft.title = document?.title ?? ''
  draft.summary = document?.summary ?? ''
  draft.content = document?.content ?? ''
  draft.published = document?.published ?? false
  draft.requiredForRegistration = document?.requiredForRegistration ?? false
}

function selectDocument(document: LegalDocumentDetailVo) {
  selectedKey.value = document.key
  setDraft(document)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    documents.value = await adminApi.legalDocuments(language.value)
    const selected = documents.value.find((document) => document.key === selectedKey.value)
      ?? documents.value[0]
      ?? null
    selectedKey.value = selected?.key ?? null
    setDraft(selected)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : t('admin.legal.loadFailed')
  } finally {
    loading.value = false
  }
}

async function save() {
  const document = selectedDocument.value
  if (!document || saving.value) {
    return
  }
  saving.value = true
  try {
    const updated = await adminApi.updateLegalDocument(document.key, language.value, {...draft})
    documents.value = documents.value.map((item) => item.key === updated.key ? updated : item)
    setDraft(updated)
    toast.success(t('admin.legal.saved'))
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.legal.saveFailed'))
  } finally {
    saving.value = false
  }
}

onMounted(load)
watch(language, load)
</script>

<template>
  <div class="mx-auto grid max-w-6xl gap-5 lg:grid-cols-[17rem_minmax(0,1fr)]">
    <aside class="min-w-0 rounded-lg border border-border/60 p-2">
      <div class="px-2 py-2">
        <p class="text-base font-semibold">{{ t('admin.legal.title') }}</p>
        <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.legal.hint') }}</p>
        <div class="mt-3 flex rounded-md bg-muted p-0.5">
          <button
            v-for="option in languages"
            :key="option.value"
            type="button"
            class="flex-1 rounded px-2 py-1.5 text-xs font-medium transition-colors"
            :class="language === option.value ? 'bg-background text-foreground' : 'text-muted-foreground'"
            @click="language = option.value"
          >
            {{ option.label }}
          </button>
        </div>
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
              <span class="block truncate text-sm font-medium">{{ document.title }}</span>
              <span class="mt-1 flex flex-wrap gap-1">
                <Badge v-if="document.published" variant="secondary" class="text-[10px]">{{ t('admin.legal.published') }}</Badge>
                <Badge v-if="document.requiredForRegistration" variant="outline" class="text-[10px]">{{ t('admin.legal.registrationRequired') }}</Badge>
              </span>
            </span>
          </span>
        </button>
      </div>
    </aside>

    <section class="min-w-0 rounded-lg border border-border/60 p-4 sm:p-5">
      <div v-if="loading" class="flex justify-center py-16">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <div v-else-if="selectedDocument" class="space-y-4">
        <div class="flex flex-wrap items-center gap-3 border-b border-border/60 pb-4">
          <div class="min-w-0 flex-1">
            <h2 class="text-lg font-semibold tracking-tight">{{ t('admin.legal.editorTitle') }}</h2>
            <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.legal.fileHint') }}</p>
          </div>
          <Button size="sm" :disabled="saving" @click="save">
            <Loader2 v-if="saving" class="size-3.5 animate-spin" />
            <Save v-else class="size-3.5" />
            {{ t('admin.save') }}
          </Button>
        </div>

        <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
        <p v-if="hasPublicationPlaceholder" class="text-sm text-amber-700 dark:text-amber-400">
          {{ t('admin.legal.publicationPlaceholderWarning') }}
        </p>

        <div class="grid gap-4 sm:grid-cols-2">
          <div class="space-y-1.5">
            <label for="legal-title" class="text-sm font-medium">{{ t('admin.legal.documentTitle') }}</label>
            <Input id="legal-title" v-model="draft.title" />
          </div>
          <div class="space-y-1.5">
            <label for="legal-summary" class="text-sm font-medium">{{ t('admin.legal.summary') }}</label>
            <Input id="legal-summary" v-model="draft.summary" />
          </div>
        </div>

        <div class="flex flex-col gap-3 border-y border-border/60 py-3 sm:flex-row sm:items-center sm:gap-6">
          <label class="flex cursor-pointer items-center gap-2 text-sm font-medium">
            <Checkbox v-model="draft.published" />
            {{ t('admin.legal.published') }}
          </label>
          <label class="flex cursor-pointer items-center gap-2 text-sm font-medium">
            <Checkbox v-model="draft.requiredForRegistration" />
            {{ t('admin.legal.registrationRequired') }}
          </label>
        </div>

        <div class="space-y-1.5">
          <label for="legal-content" class="text-sm font-medium">{{ t('admin.legal.content') }}</label>
          <textarea
            id="legal-content"
            v-model="draft.content"
            class="min-h-[32rem] w-full resize-y rounded-md border border-input bg-transparent px-3 py-2 font-mono text-sm leading-6 outline-none ring-offset-background placeholder:text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
            spellcheck="false"
          />
        </div>
      </div>
      <div v-else class="py-16 text-center text-sm text-muted-foreground">{{ t('admin.legal.empty') }}</div>
    </section>
  </div>
</template>
