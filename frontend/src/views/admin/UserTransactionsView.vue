<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {useRoute} from 'vue-router'
import {useI18n} from 'vue-i18n'
import {adminApi} from '@/lib/services'
import type {TransactionVo} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Loader2} from 'lucide-vue-next'

const { t } = useI18n()
const route = useRoute()
const userId = computed(() => Number(route.params.userId))
const items = ref<TransactionVo[]>([])
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = (await adminApi.userTransactions(userId.value)) ?? []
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
      <div v-for="tx in items" :key="`${tx.instrumentId}-${tx.txDate}`" class="flex items-center gap-4 rounded-lg px-4 py-3 border-b border-border/20 last:border-b-0">
        <div class="min-w-0 flex-1">
          <div class="flex items-center gap-2">
            <span class="font-mono text-sm font-medium">{{ tx.instrumentId }}</span>
            <Badge :variant="tx.txType === 'BUY' ? 'secondary' : 'destructive'" class="text-[10px]">{{ tx.txType }}</Badge>
            <Badge variant="outline" class="text-[10px]">{{ tx.currency }}</Badge>
          </div>
          <p class="mt-0.5 text-xs text-muted-foreground">
            {{ t('admin.userDetail.qty') }}: {{ tx.quantity }} · {{ t('admin.userDetail.price') }}: {{ tx.price }} · {{ tx.txDate }}
          </p>
        </div>
      </div>
      <p v-if="!items.length" class="py-8 text-center text-muted-foreground">--</p>
    </div>
  </div>
</template>
