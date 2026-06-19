<script setup lang="ts">
import {computed, onMounted, reactive, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {adminApi} from '@/lib/services'
import type {ConfigItemVo} from '@/lib/types'
import {Button} from '@/components/ui/button'
import {Input} from '@/components/ui/input'
import {Badge} from '@/components/ui/badge'
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip'
import {Loader2, RotateCcw, Save} from 'lucide-vue-next'

const { t } = useI18n()

const items = ref<ConfigItemVo[]>([])
const loading = ref(false)
const error = ref('')
const drafts = reactive<Record<string, string>>({})
const originals = reactive<Record<string, string>>({})
const saving = ref(false)

const hasChanges = computed(() =>
  items.value.some((it) => {
    if (it.secret) {
        return drafts[it.key]?.length > 0
    }
    return drafts[it.key] !== originals[it.key]
  }),
)

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = await adminApi.config()
    for (const it of items.value) {
      const val = it.secret ? '' : (it.value ?? '')
      drafts[it.key] = val
      originals[it.key] = val
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

async function saveAll() {
  const changed = items.value.filter((it) => {
    if (it.secret) {
        return drafts[it.key]?.length > 0
    }
    return drafts[it.key] !== originals[it.key]
  })
  if (changed.length === 0) {
      return
  }
  saving.value = true
  try {
    for (const item of changed) {
      await adminApi.setConfig(item.key, drafts[item.key] ?? '')
    }
    toast.success(t('admin.configSaved'))
    await load()
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  } finally {
    saving.value = false
  }
}

async function reset(item: ConfigItemVo) {
  try {
    await adminApi.resetConfig(item.key)
    toast.success(t('admin.configReset'))
    await load()
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="mb-4 flex items-center justify-between">
      <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
      <div class="ml-auto">
        <Button size="sm" :disabled="saving || !hasChanges" @click="saveAll">
          <Loader2 v-if="saving" class="size-3.5 animate-spin" />
          <Save v-else class="size-3.5" />
          <span class="ml-1">{{ t('common.save') }}</span>
        </Button>
      </div>
    </div>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-3">
      <div
        v-for="item in items"
        :key="item.key"
        class="rounded-lg border border-border/60 p-4 transition-colors hover:border-border"
      >
        <div class="flex items-start justify-between gap-4">
          <div class="min-w-0 flex-1">
            <div class="flex items-center gap-2">
              <code class="text-sm font-medium">{{ item.key }}</code>
              <Badge v-if="item.secret" variant="destructive" class="text-[10px]">secret</Badge>
              <Badge variant="secondary" class="text-[10px]">{{ item.source }}</Badge>
            </div>
            <p v-if="item.description" class="mt-1 text-sm text-muted-foreground">{{ item.description }}</p>
          </div>
          <Tooltip>
            <TooltipTrigger as-child>
              <Button
                variant="ghost"
                size="icon-sm"
                :aria-label="t('admin.reset')"
                @click="reset(item)"
              >
                <RotateCcw class="size-3.5" />
              </Button>
            </TooltipTrigger>
            <TooltipContent>{{ t('admin.reset') }}</TooltipContent>
          </Tooltip>
        </div>

        <div class="mt-3">
          <Input
            v-model="drafts[item.key]"
            :type="item.secret ? 'password' : 'text'"
            :placeholder="item.secret ? t('admin.newValuePlaceholder') : (item.value ?? '')"
          />
        </div>
      </div>
    </div>
  </div>
</template>
