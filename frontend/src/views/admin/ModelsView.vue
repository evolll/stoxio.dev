<script setup lang="ts">
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {adminApi} from '@/lib/services'
import type {AdminAiModelVo, AdminAiModelRequest} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Checkbox} from '@/components/ui/checkbox'
import {Input} from '@/components/ui/input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import {Loader2, Save} from 'lucide-vue-next'

const {t} = useI18n()

const models = ref<AdminAiModelVo[]>([])
const loading = ref(false)
const editing = ref<string | null>(null)

// Per-tier edit state.
const editForm = ref<Partial<AdminAiModelRequest>>({})

const tierLabels: Record<string, string> = {
  FREE: t('model.tierFree'),
  STANDARD: t('model.tierStandard'),
  PRO: t('model.tierPro'),
}

async function load() {
  loading.value = true
  try {
    models.value = await adminApi.models()
  } catch {
    toast.error(t('admin.loadFailed'))
  } finally {
    loading.value = false
  }
}

function startEdit(model: AdminAiModelVo) {
  editing.value = model.tier
  editForm.value = {
    tier: model.tier,
    slug: model.slug,
    displayName: model.displayName,
    provider: model.provider,
    baseUrl: model.baseUrl,
    apiKey: '',
    modelName: model.modelName,
    contextWindow: model.contextWindow,
    enabled: model.enabled,
  }
}

function cancelEdit() {
  editing.value = null
  editForm.value = {}
}

async function toggleEnabled(model: AdminAiModelVo) {
  try {
    const updated = await adminApi.updateModel(model.tier, { enabled: !model.enabled } as AdminAiModelRequest)
    const idx = models.value.findIndex((m) => m.tier === model.tier)
    if (idx >= 0) {
      models.value[idx] = updated
    }
    toast.success(t('admin.saved'))
  } catch {
    toast.error(t('admin.saveFailed'))
  }
}

async function save() {
  const tier = editing.value
  if (!tier) {
    return
  }
  const body: AdminAiModelRequest = {
    ...editForm.value,
    tier: tier as AdminAiModelVo['tier'],
  } as AdminAiModelRequest
  try {
    const updated = await adminApi.updateModel(tier, body)
    const idx = models.value.findIndex((m) => m.tier === tier)
    if (idx >= 0) {
      models.value[idx] = updated
    }
    editing.value = null
    toast.success(t('admin.saved'))
  } catch {
    toast.error(t('admin.saveFailed'))
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-3">
      <div v-for="model in models" :key="model.tier" class="rounded-lg border border-border/40 p-4">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <span class="text-sm font-medium">{{ tierLabels[model.tier] ?? model.tier }}</span>
            <button
              type="button"
              class="cursor-pointer transition-opacity hover:opacity-80"
              :title="model.enabled ? t('admin.announcement.disable') : t('admin.announcement.enable')"
              @click.stop="toggleEnabled(model)"
            >
              <Badge :variant="model.enabled ? 'secondary' : 'outline'" class="text-[10px]">
                {{ model.enabled ? t('schedule.on') : t('schedule.off') }}
              </Badge>
            </button>
          </div>
          <button
            v-if="editing !== model.tier"
            class="rounded-md px-2.5 py-1 text-xs font-medium text-muted-foreground transition-colors hover:bg-accent hover:text-foreground"
            @click="startEdit(model)"
          >
            {{ t('admin.edit') }}
          </button>
        </div>

        <!-- Read-only row -->
        <div v-if="editing !== model.tier" class="mt-2 grid grid-cols-3 gap-2 text-[11px] text-muted-foreground">
          <div>
            <span class="font-medium text-foreground">{{ model.modelName }}</span>
            <span class="ml-1">{{ model.provider }}</span>
          </div>
          <div>{{ model.baseUrl }}</div>
          <div class="text-right">{{ model.contextWindow }} tokens</div>
        </div>

        <!-- Edit form -->
        <div v-else class="mt-3 space-y-3">
          <div class="grid grid-cols-2 gap-3">
            <div>
              <label class="text-[10px] text-muted-foreground">Slug</label>
              <Input v-model="editForm.slug!" class="mt-0.5 h-8 text-xs" />
            </div>
            <div>
              <label class="text-[10px] text-muted-foreground">{{ t('admin.modelsDisplayName') }}</label>
              <Input v-model="editForm.displayName!" class="mt-0.5 h-8 text-xs" />
            </div>
            <div>
              <label class="text-[10px] text-muted-foreground">Provider</label>
              <Select v-model="editForm.provider!">
                <SelectTrigger class="mt-0.5 h-8 text-xs">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="openai">OpenAI-compatible</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div>
              <label class="text-[10px] text-muted-foreground">Model name</label>
              <Input v-model="editForm.modelName!" class="mt-0.5 h-8 text-xs" />
            </div>
            <div class="col-span-2">
              <label class="text-[10px] text-muted-foreground">Base URL</label>
              <Input v-model="editForm.baseUrl!" class="mt-0.5 h-8 text-xs" />
            </div>
            <div>
              <label class="text-[10px] text-muted-foreground">API Key</label>
              <Input v-model="editForm.apiKey!" class="mt-0.5 h-8 text-xs" placeholder="(unchanged)" />
            </div>
            <div>
              <label class="text-[10px] text-muted-foreground">Context window</label>
              <Input v-model.number="editForm.contextWindow!" type="number" class="mt-0.5 h-8 text-xs" />
            </div>
          </div>
          <label class="flex items-center gap-2 text-sm">
            <Checkbox v-model="editForm.enabled!" />
            {{ t('admin.announcement.fieldEnabled') }}
          </label>
          <div class="flex items-center gap-2">
            <button class="flex items-center gap-1 rounded-lg bg-primary px-3 py-1.5 text-xs font-medium text-primary-foreground hover:opacity-90" @click="save">
              <Save class="size-3" />{{ t('admin.save') }}
            </button>
            <button class="rounded-lg px-3 py-1.5 text-xs font-medium text-muted-foreground hover:bg-accent" @click="cancelEdit">
              {{ t('common.cancel') }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
