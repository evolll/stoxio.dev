<script setup lang="ts">
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {adminApi} from '@/lib/services'
import type {UserRole, UserVo} from '@/lib/types'
import {Button} from '@/components/ui/button'
import {Badge} from '@/components/ui/badge'
import {Loader2} from 'lucide-vue-next'

const { t } = useI18n()

const users = ref<UserVo[]>([])
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    users.value = (await adminApi.users()) ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

function statusText(u: UserVo): string {
  if (u.canceled) {
      return t('admin.statusCanceled')
  }
  if (u.locked) {
      return t('admin.statusLocked')
  }
  if (!u.enabled) {
      return t('admin.statusDisabled')
  }
  return t('admin.statusActive')
}

function statusVariant(u: UserVo): 'default' | 'secondary' | 'destructive' | 'outline' {
  if (u.canceled || !u.enabled) {
      return 'destructive'
  }
  if (u.locked) {
      return 'outline'
  }
  return 'secondary'
}

async function toggleEnabled(u: UserVo) {
  try {
    const updated = await adminApi.setUserEnabled(u.userId, !u.enabled)
    Object.assign(u, updated)
    toast.success(t('admin.userUpdated'))
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
  }
}

async function changeRole(u: UserVo, role: UserRole) {
  if (role === u.role) {
      return
  }
  try {
    const updated = await adminApi.setUserRole(u.userId, role)
    Object.assign(u, updated)
    toast.success(t('admin.userUpdated'))
  } catch (e) {
    toast.error(e instanceof Error ? e.message : t('admin.updateFailed'))
    await load()
  }
}

function formatDate(dateStr: string): string {
  return new Date(dateStr).toLocaleString()
}

onMounted(load)
</script>

<template>
  <div>
    <p v-if="error" class="mb-4 text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-2">
      <div
        v-for="u in users"
        :key="u.userId"
        class="flex items-center gap-4 rounded-lg border border-border/60 px-4 py-3 transition-colors hover:border-border"
      >
        <!-- User info -->
        <div class="min-w-0 flex-1">
          <div class="flex items-center gap-2">
            <span class="font-medium">{{ u.username }}</span>
            <Badge variant="outline" class="text-xs">{{ u.role }}</Badge>
            <Badge :variant="statusVariant(u)" class="text-xs">{{ statusText(u) }}</Badge>
          </div>
          <div class="mt-0.5 flex items-center gap-3 text-sm text-muted-foreground">
            <span>{{ u.email || '—' }}</span>
            <span>{{ formatDate(u.createTime) }}</span>
          </div>
        </div>

        <!-- Actions -->
        <div class="flex shrink-0 items-center gap-2">
          <select
            class="h-8 rounded-md border border-border bg-background px-2 text-sm"
            :value="u.role"
            @change="changeRole(u, ($event.target as HTMLSelectElement).value as UserRole)"
          >
            <option value="USER">USER</option>
            <option value="ADMIN">ADMIN</option>
          </select>

          <Button
            size="sm"
            :variant="u.enabled ? 'outline' : 'default'"
            @click="toggleEnabled(u)"
          >
            {{ u.enabled ? t('admin.disable') : t('admin.enable') }}
          </Button>
        </div>
      </div>

      <p v-if="!users.length" class="py-8 text-center text-muted-foreground">
        --
      </p>
    </div>
  </div>
</template>
