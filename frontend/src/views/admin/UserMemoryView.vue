<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {useRoute} from 'vue-router'
import {useI18n} from 'vue-i18n'
import {adminApi} from '@/lib/services'
import type {UserMemoryVo} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Loader2} from 'lucide-vue-next'

const { t } = useI18n()
const route = useRoute()
const userId = computed(() => Number(route.params.userId))
const items = ref<UserMemoryVo[]>([])
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = (await adminApi.userMemory(userId.value)) ?? []
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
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
      <div v-for="item in items" :key="item.name" class="rounded-lg px-4 py-3 border-b border-border/20 last:border-b-0">
        <div class="flex items-center gap-2">
          <code class="text-sm font-medium">{{ item.name }}</code>
          <Badge variant="outline" class="text-[10px]">{{ item.type }}</Badge>
        </div>
        <p class="mt-0.5 text-xs text-muted-foreground">{{ item.description }}</p>
        <p class="mt-1 text-sm text-muted-foreground">{{ item.content }}</p>
        <p class="mt-1 text-xs text-muted-foreground/70">{{ new Date(item.updatedAt).toLocaleString() }}</p>
      </div>
      <p v-if="!items.length" class="py-8 text-center text-muted-foreground">--</p>
    </div>
  </div>
</template>
