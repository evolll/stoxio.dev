<script setup lang="ts">
// Admin invitation code management: batch-generate codes, list them, toggle/delete, and trace the
// users each code registered.
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {Loader2, Ticket, Trash2, Users} from 'lucide-vue-next'
import {invitationApi} from '@/lib/services'
import type {InvitationCodeUsageVo, InvitationCodeVo} from '@/lib/types'
import {Button} from '@/components/ui/button'
import {Badge} from '@/components/ui/badge'
import {Input} from '@/components/ui/input'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

const { t } = useI18n()

const codes = ref<InvitationCodeVo[]>([])
const loading = ref(false)
const error = ref('')

const form = ref({ count: 10, maxUses: 1, expiresInDays: 0, note: '' })
const generating = ref(false)

// Usage trace dialog state.
const usagesOpen = ref(false)
const usagesLoading = ref(false)
const usages = ref<InvitationCodeUsageVo[]>([])
const activeCode = ref<InvitationCodeVo | null>(null)

async function load() {
  loading.value = true
  error.value = ''
  try {
    codes.value = (await invitationApi.list()) ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

async function generate() {
  if (generating.value) {
    return
  }
  generating.value = true
  try {
    // The backend expects an absolute expiry instant; translate the day offset here, and omit it for
    // a never-expiring batch.
    const expiresAt =
      form.value.expiresInDays > 0
        ? new Date(Date.now() + form.value.expiresInDays * 86400000).toISOString()
        : null
    await invitationApi.generate({
      count: form.value.count,
      maxUses: form.value.maxUses,
      expiresAt,
      note: form.value.note || null,
    })
    toast.success(t('admin.invitation.generated'))
    await load()
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.invitation.generateFailed'))
  } finally {
    generating.value = false
  }
}

async function toggleEnabled(code: InvitationCodeVo) {
  try {
    const updated = await invitationApi.setEnabled(code.id, !code.enabled)
    Object.assign(code, updated)
    toast.success(t('admin.userUpdated'))
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  }
}

async function remove(code: InvitationCodeVo) {
  if (!window.confirm(t('admin.invitation.confirmDelete'))) {
    return
  }
  try {
    await invitationApi.remove(code.id)
    toast.success(t('admin.invitation.deleted'))
    codes.value = codes.value.filter((c) => c.id !== code.id)
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.invitation.deleteFailed'))
  }
}

async function openUsages(code: InvitationCodeVo) {
  activeCode.value = code
  usagesOpen.value = true
  usagesLoading.value = true
  usages.value = []
  try {
    usages.value = (await invitationApi.usages(code.id)) ?? []
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.loadFailed'))
  } finally {
    usagesLoading.value = false
  }
}

function usesText(code: InvitationCodeVo): string {
  const cap = code.maxUses < 0 ? t('admin.invitation.unlimited') : code.maxUses
  return `${code.usedCount} / ${cap}`
}

function expiresText(code: InvitationCodeVo): string {
  // The backend uses the epoch instant as the "never expires" sentinel.
  if (!code.expiresAt || new Date(code.expiresAt).getTime() <= 0) {
    return t('admin.invitation.neverExpires')
  }
  return new Date(code.expiresAt).toLocaleString()
}

function formatDate(dateStr: string): string {
  return new Date(dateStr).toLocaleString()
}

onMounted(load)
</script>

<template>
  <div>
    <p v-if="error" class="mb-4 text-destructive">{{ error }}</p>

    <!-- Generate form -->
    <div class="mb-6 rounded-lg border border-border/60 p-4">
      <div class="mb-3 flex items-center gap-2 text-base font-medium">
        <Ticket class="size-4" />{{ t('admin.invitation.generate') }}
      </div>
      <div class="flex flex-wrap items-end gap-3">
        <div class="space-y-1.5">
          <label class="text-sm font-medium">{{ t('admin.invitation.count') }}</label>
          <Input v-model.number="form.count" type="number" min="1" class="w-24" />
        </div>
        <div class="space-y-1.5">
          <label class="text-sm font-medium">{{ t('admin.invitation.maxUses') }}</label>
          <Input v-model.number="form.maxUses" type="number" min="-1" class="w-24" />
        </div>
        <div class="space-y-1.5">
          <label class="text-sm font-medium">{{ t('admin.invitation.expiresInDays') }}</label>
          <Input v-model.number="form.expiresInDays" type="number" min="0" class="w-28" />
        </div>
        <div class="min-w-48 flex-1 space-y-1.5">
          <label class="text-sm font-medium">{{ t('admin.invitation.note') }}</label>
          <Input v-model="form.note" :placeholder="t('admin.invitation.notePlaceholder')" />
        </div>
        <Button :disabled="generating" @click="generate">
          <Loader2 v-if="generating" class="size-4 animate-spin" />
          {{ t('admin.invitation.generate') }}
        </Button>
      </div>
    </div>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-2">
      <div
        v-for="code in codes"
        :key="code.id"
        class="flex items-center gap-4 rounded-lg border border-border/60 px-4 py-3 transition-colors hover:border-border"
      >
        <div class="min-w-0 flex-1">
          <div class="flex items-center gap-2">
            <span class="font-mono font-medium">{{ code.code }}</span>
            <Badge :variant="code.enabled ? 'secondary' : 'destructive'" class="text-xs">
              {{ code.enabled ? t('admin.invitation.enabled') : t('admin.invitation.disabled') }}
            </Badge>
            <span v-if="code.metadata?.note" class="text-xs text-muted-foreground">{{ code.metadata.note }}</span>
          </div>
          <div class="mt-0.5 flex items-center gap-3 text-sm text-muted-foreground">
            <span>{{ t('admin.invitation.uses') }}: {{ usesText(code) }}</span>
            <span>{{ t('admin.invitation.expiresAt') }}: {{ expiresText(code) }}</span>
          </div>
        </div>

        <div class="flex shrink-0 items-center gap-2">
          <Button size="sm" variant="ghost" @click="openUsages(code)">
            <Users class="size-4" />{{ t('admin.invitation.viewUsages') }}
          </Button>
          <Button size="sm" :variant="code.enabled ? 'outline' : 'default'" @click="toggleEnabled(code)">
            {{ code.enabled ? t('admin.invitation.disabled') : t('admin.invitation.enabled') }}
          </Button>
          <Button size="sm" variant="ghost" @click="remove(code)">
            <Trash2 class="size-4 text-destructive" />
          </Button>
        </div>
      </div>

      <p v-if="!codes.length" class="py-8 text-center text-muted-foreground">
        {{ t('admin.invitation.noCodes') }}
      </p>
    </div>

    <!-- Usage trace dialog -->
    <Dialog v-model:open="usagesOpen">
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{{ t('admin.invitation.usagesTitle') }}</DialogTitle>
          <DialogDescription v-if="activeCode" class="font-mono">{{ activeCode.code }}</DialogDescription>
        </DialogHeader>
        <div v-if="usagesLoading" class="flex items-center justify-center py-8">
          <Loader2 class="size-5 animate-spin text-muted-foreground" />
        </div>
        <div v-else class="space-y-2">
          <div
            v-for="usage in usages"
            :key="usage.id"
            class="rounded-lg border border-border/60 px-3 py-2"
          >
            <div class="flex items-center justify-between">
              <span class="font-medium">{{ usage.username ?? `#${usage.userId}` }}</span>
              <span class="text-sm text-muted-foreground">{{ formatDate(usage.registeredAt) }}</span>
            </div>
            <div class="text-sm text-muted-foreground">{{ usage.email ?? '--' }}</div>
          </div>
          <p v-if="!usages.length" class="py-6 text-center text-muted-foreground">
            {{ t('admin.invitation.noUsages') }}
          </p>
        </div>
      </DialogContent>
    </Dialog>
  </div>
</template>
