<script setup lang="ts">
import {computed} from 'vue'
import {useChatStore} from '@/stores/chat'
import {useI18n} from 'vue-i18n'
import {Zap, Sparkles} from 'lucide-vue-next'
import type {Component} from 'vue'
import type {HTMLAttributes} from 'vue'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'

defineProps<{ class?: HTMLAttributes['class'] }>()

const chat = useChatStore()
const {t} = useI18n()

const iconMap: Record<string, Component> = {
  FREE: Zap,
  STANDARD: Sparkles,
  PRO: Sparkles,
}

const labelMap: Record<string, string> = {
  FREE: t('model.tierFree'),
  STANDARD: t('model.tierStandard'),
  PRO: t('model.tierPro'),
}

const currentIcon = computed(() => iconMap[chat.tier] ?? Zap)
</script>

<template>
  <Select v-if="chat.tiers.length > 1" v-model="chat.tier" :class="$attrs.class">
    <SelectTrigger
      class="h-full min-w-0 gap-1 rounded-xl border border-border/60 bg-background/95 px-3 text-[10px] font-medium text-muted-foreground shadow-lg backdrop-blur-md transition-colors hover:border-primary/30 focus:ring-0 [&>svg]:hidden"
    >
      <span class="flex items-center gap-1">
        <component :is="currentIcon" class="size-3 shrink-0" />
        <SelectValue />
      </span>
    </SelectTrigger>
    <SelectContent>
      <SelectItem v-for="ti in chat.tiers" :key="ti.tier" :value="ti.tier">
        {{ labelMap[ti.tier] ?? ti.tier }}
      </SelectItem>
    </SelectContent>
  </Select>
</template>
