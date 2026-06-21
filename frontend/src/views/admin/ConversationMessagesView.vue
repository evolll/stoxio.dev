<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {useRoute} from 'vue-router'
import {useI18n} from 'vue-i18n'
import {adminApi} from '@/lib/services'
import type {ChatMessageView, ContentBlock} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Loader2} from 'lucide-vue-next'

const { t } = useI18n()
const route = useRoute()
const conversationId = computed(() => String(route.params.id))

const messages = ref<ChatMessageView[]>([])
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    messages.value = (await adminApi.conversationMessages(conversationId.value)) ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

function roleVariant(role: string): 'default' | 'secondary' | 'destructive' | 'outline' {
  return role === 'USER' ? 'secondary' : 'outline'
}

function contentText(content: ChatMessageView['content'] | string | ContentBlock[] | null): string {
  if (typeof content === 'string') {
    return content
  }
  // ContentBlock array — extract text blocks
  if (content && typeof content === 'object') {
    const blocks = Array.isArray(content) ? content : content.blocks
    if (Array.isArray(blocks)) {
      return blocks.map((block) => block.text ?? '').filter(Boolean).join(' ')
    }
  }
  return JSON.stringify(content)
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
        v-for="msg in messages"
        :key="msg.id"
        class="rounded-lg px-4 py-3 border-b border-border/20 last:border-b-0"
      >
        <div class="flex items-center gap-2 mb-1">
          <Badge :variant="roleVariant(msg.role)" class="text-[10px]">{{ msg.role }}</Badge>
          <span class="text-[10px] text-muted-foreground">{{ new Date(msg.createdAt).toLocaleString() }}</span>
        </div>
        <p class="text-sm whitespace-pre-wrap text-muted-foreground">{{ contentText(msg.content) }}</p>
        <div v-if="msg.usage" class="mt-1.5 flex gap-3 text-[10px] text-muted-foreground/60">
          <span>in: {{ msg.usage.inputTokens }}</span>
          <span>out: {{ msg.usage.outputTokens }}</span>
        </div>
      </div>
      <p v-if="!messages.length" class="py-8 text-center text-muted-foreground">--</p>
    </div>
  </div>
</template>
