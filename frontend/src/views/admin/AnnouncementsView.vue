<script setup lang="ts">
import {onMounted, reactive, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {adminAnnouncementApi} from '@/lib/services'
import type {AnnouncementType, AnnouncementVo} from '@/lib/types'
import {Button} from '@/components/ui/button'
import {Badge} from '@/components/ui/badge'
import {Input} from '@/components/ui/input'
import {
    Dialog,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from '@/components/ui/dialog'
import {Loader2, Pencil, Plus, Trash2} from 'lucide-vue-next'

const { t } = useI18n()

const TYPE_OPTIONS: AnnouncementType[] = ['INFO', 'WARNING', 'MAINTENANCE']

const items = ref<AnnouncementVo[]>([])
const loading = ref(false)
const error = ref('')

const dialogOpen = ref(false)
const saving = ref(false)
// The announcement being edited; null id means "create".
const form = reactive<{
  id: string | null
  type: AnnouncementType
  title: string
  content: string
  enabled: boolean
}>({
  id: null,
  type: 'INFO',
  title: '',
  content: '',
  enabled: true,
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = (await adminAnnouncementApi.list()) ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.id = null
  form.type = 'INFO'
  form.title = ''
  form.content = ''
  form.enabled = true
  dialogOpen.value = true
}

function openEdit(item: AnnouncementVo) {
  form.id = item.id
  form.type = item.type
  form.title = item.title
  form.content = item.content
  form.enabled = item.enabled
  dialogOpen.value = true
}

async function save() {
  if (!form.title.trim() || !form.content.trim()) {
    return
  }
  saving.value = true
  try {
    const body = {
      type: form.type,
      title: form.title,
      content: form.content,
      enabled: form.enabled,
    }
    if (form.id) {
      await adminAnnouncementApi.update(form.id, body)
    } else {
      await adminAnnouncementApi.create(body)
    }
    dialogOpen.value = false
    toast.success(t('admin.announcement.saved'))
    await load()
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  } finally {
    saving.value = false
  }
}

async function toggleEnabled(item: AnnouncementVo) {
  try {
    const updated = await adminAnnouncementApi.setEnabled(item.id, !item.enabled)
    Object.assign(item, updated)
    toast.success(t('admin.announcement.saved'))
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  }
}

async function remove(item: AnnouncementVo) {
  if (!confirm(t('admin.announcement.confirmDelete'))) {
    return
  }
  try {
    await adminAnnouncementApi.remove(item.id)
    items.value = items.value.filter((it) => it.id !== item.id)
    toast.success(t('admin.announcement.deleted'))
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  }
}

function typeVariant(type: AnnouncementType): 'default' | 'secondary' | 'destructive' | 'outline' {
  switch (type) {
    case 'WARNING':
      return 'destructive'
    case 'MAINTENANCE':
      return 'outline'
    default:
      return 'secondary'
  }
}

function formatDate(dateStr: string): string {
  return new Date(dateStr).toLocaleString()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="mb-4 flex items-center justify-between">
      <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
      <Button size="sm" class="ml-auto" @click="openCreate">
        <Plus class="size-3.5" />
        <span class="ml-1">{{ t('admin.announcement.create') }}</span>
      </Button>
    </div>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-2">
      <div
        v-for="item in items"
        :key="item.id"
        class="flex items-start gap-4 rounded-lg border border-border/60 px-4 py-3 transition-colors hover:border-border"
      >
        <div class="min-w-0 flex-1">
          <div class="flex items-center gap-2">
            <span class="font-medium">{{ item.title }}</span>
            <Badge :variant="typeVariant(item.type)" class="text-[10px]">
              {{ t(`admin.announcement.type.${item.type}`) }}
            </Badge>
            <Badge v-if="!item.enabled" variant="outline" class="text-[10px]">
              {{ t('admin.announcement.disabled') }}
            </Badge>
          </div>
          <p class="mt-0.5 line-clamp-2 text-sm text-muted-foreground">{{ item.content }}</p>
          <p class="mt-1 text-xs text-muted-foreground/70">{{ formatDate(item.publishedAt) }}</p>
        </div>

        <div class="flex shrink-0 items-center gap-1">
          <Button size="sm" variant="outline" @click="toggleEnabled(item)">
            {{ item.enabled ? t('admin.announcement.disable') : t('admin.announcement.enable') }}
          </Button>
          <Button variant="ghost" size="icon-sm" :aria-label="t('admin.announcement.edit')" @click="openEdit(item)">
            <Pencil class="size-3.5" />
          </Button>
          <Button variant="ghost" size="icon-sm" :aria-label="t('admin.announcement.delete')" @click="remove(item)">
            <Trash2 class="size-3.5 text-destructive" />
          </Button>
        </div>
      </div>

      <p v-if="!items.length" class="py-8 text-center text-muted-foreground">
        {{ t('admin.announcement.empty') }}
      </p>
    </div>

    <!-- Create / edit dialog -->
    <Dialog v-model:open="dialogOpen">
      <DialogContent>
        <DialogHeader>
          <DialogTitle>
            {{ form.id ? t('admin.announcement.editTitle') : t('admin.announcement.createTitle') }}
          </DialogTitle>
        </DialogHeader>

        <div class="space-y-3">
          <div>
            <label class="mb-1 block text-sm text-muted-foreground">{{ t('admin.announcement.fieldType') }}</label>
            <select
              v-model="form.type"
              class="h-9 w-full rounded-md border border-border bg-background px-2 text-sm"
            >
              <option v-for="opt in TYPE_OPTIONS" :key="opt" :value="opt">
                {{ t(`admin.announcement.type.${opt}`) }}
              </option>
            </select>
          </div>
          <div>
            <label class="mb-1 block text-sm text-muted-foreground">{{ t('admin.announcement.fieldTitle') }}</label>
            <Input v-model="form.title" :placeholder="t('admin.announcement.fieldTitle')" />
          </div>
          <div>
            <label class="mb-1 block text-sm text-muted-foreground">{{ t('admin.announcement.fieldContent') }}</label>
            <textarea
              v-model="form.content"
              rows="4"
              class="w-full resize-none rounded-md border border-border bg-background px-3 py-2 text-sm outline-none focus:border-primary/50"
              :placeholder="t('admin.announcement.fieldContent')"
            />
          </div>
          <label class="flex items-center gap-2 text-sm">
            <input v-model="form.enabled" type="checkbox" class="size-4 rounded border-border" />
            {{ t('admin.announcement.fieldEnabled') }}
          </label>
        </div>

        <DialogFooter>
          <Button variant="outline" @click="dialogOpen = false">{{ t('common.cancel') }}</Button>
          <Button :disabled="saving || !form.title.trim() || !form.content.trim()" @click="save">
            <Loader2 v-if="saving" class="size-3.5 animate-spin" />
            <span :class="saving ? 'ml-1' : ''">{{ t('common.save') }}</span>
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  </div>
</template>
