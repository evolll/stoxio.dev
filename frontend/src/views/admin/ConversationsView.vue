<script setup lang="ts">
import {onMounted, ref} from 'vue'
import {useRouter} from 'vue-router'
import {useI18n} from 'vue-i18n'
import {adminApi} from '@/lib/services'
import type {AdminConversationVo} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Button} from '@/components/ui/button'
import {ChevronLeft, ChevronRight, Loader2} from 'lucide-vue-next'

const { t } = useI18n()
const router = useRouter()
const PAGE_SIZE = 25

const items = ref<AdminConversationVo[]>([])
const loading = ref(false)
const error = ref('')
const page = ref(0)
const total = ref(0)
const totalPages = ref(0)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await adminApi.conversations(page.value, PAGE_SIZE)
    items.value = result?.content ?? []
    total.value = result?.total ?? 0
    totalPages.value = result?.totalPages ?? 0
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

function prevPage() {
  if (page.value > 0) {
    page.value--
    load()
  }
}

function nextPage() {
  if (page.value < totalPages.value - 1) {
    page.value++
    load()
  }
}

function viewMessages(conversationId: string) {
  router.push({ name: 'admin-conversation-messages', params: { id: conversationId } })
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
        v-for="item in items"
        :key="item.id"
        class="flex cursor-pointer items-center gap-4 rounded-lg border border-border/60 px-4 py-3 transition-colors hover:border-border"
        @click="viewMessages(item.id)"
      >
        <div class="min-w-0 flex-1">
          <div class="flex items-center gap-2">
            <span class="font-medium">{{ item.title }}</span>
            <Badge variant="secondary" class="text-[10px]" v-if="item.pinned">{{ t('chat.pin') }}</Badge>
          </div>
          <p class="mt-0.5 text-xs text-muted-foreground">
            ID: {{ item.id }} · {{ t('admin.userDetail.entry.conversations') }}: {{ item.userId }}
          </p>
        </div>
        <p class="shrink-0 text-xs text-muted-foreground">
          {{ new Date(item.updatedAt).toLocaleString() }}
        </p>
      </div>

      <!-- Pagination -->
      <div v-if="total > PAGE_SIZE" class="flex items-center justify-between pt-2">
        <span class="text-xs text-muted-foreground">
          {{ page * PAGE_SIZE + 1 }}-{{ Math.min((page + 1) * PAGE_SIZE, total) }} / {{ total }}
        </span>
        <div class="flex gap-1">
          <Button size="icon-sm" variant="outline" :disabled="page <= 0" @click="prevPage">
            <ChevronLeft class="size-3.5" />
          </Button>
          <Button size="icon-sm" variant="outline" :disabled="page >= totalPages - 1" @click="nextPage">
            <ChevronRight class="size-3.5" />
          </Button>
        </div>
      </div>

      <p v-if="!items.length" class="py-8 text-center text-muted-foreground">--</p>
    </div>
  </div>
</template>
