<script setup lang="ts">
// Admin collection panel: data-freshness timestamps plus a manual trigger that
// runs the quote and news collectors once (POST /admin/collection/trigger).
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {Loader2, RefreshCw} from 'lucide-vue-next'
import {adminApi} from '@/lib/services'
import type {CollectionStatusVo} from '@/lib/types'
import {Button} from '@/components/ui/button'

const { t } = useI18n()

const status = ref<CollectionStatusVo | null>(null)
const loading = ref(false)
const triggering = ref(false)
const error = ref('')

const statusItems = [
  { key: 'lastQuoteTime', labelKey: 'admin.lastQuote' },
  { key: 'lastNewsTime', labelKey: 'admin.lastNews' },
  { key: 'lastMacroTime', labelKey: 'admin.lastMacro' },
] as const

function formatTime(value: string | null | undefined): string {
  if (!value) {
      return t('admin.never')
  }
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? String(value) : d.toLocaleString()
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    status.value = await adminApi.collectionStatus()
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

async function trigger() {
  triggering.value = true
  try {
    await adminApi.triggerCollection()
    toast.success(t('admin.triggered'))
    await load()
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.triggerFailed'))
  } finally {
    triggering.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <p v-if="error" class="mb-4 text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <template v-else>
      <div class="grid gap-3 sm:grid-cols-3">
        <div
          v-for="item in statusItems"
          :key="item.key"
          class="rounded-lg border border-border/30 px-4 py-4 transition-colors hover:border-border/50"
        >
          <div class="text-sm text-muted-foreground">{{ t(item.labelKey) }}</div>
          <div class="mt-1 text-base font-medium tabular-nums">
            {{ formatTime(status?.[item.key]) }}
          </div>
        </div>
      </div>

      <div class="mt-4">
        <Button :disabled="triggering" @click="trigger">
          <Loader2 v-if="triggering" class="size-4 animate-spin" />
          <RefreshCw v-else class="size-4" />
          {{ t('admin.trigger') }}
        </Button>
      </div>
    </template>
  </div>
</template>
