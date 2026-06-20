<script setup lang="ts">
import {useChatStore} from '@/stores/chat'
import {useI18n} from 'vue-i18n'
import {Zap, Sparkles} from 'lucide-vue-next'
import type {Component} from 'vue'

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

const currentIcon = iconMap[chat.tier] ?? Zap
</script>

<template>
  <div v-if="chat.tiers.length > 1" class="relative">
    <select
      v-model="chat.tier"
      class="appearance-none rounded-md border border-border/60 bg-background/95 px-2 py-0.5 pr-5 text-[10px] font-medium text-muted-foreground outline-none backdrop-blur-md transition-colors hover:border-primary/30 focus:border-primary/30"
    >
      <option v-for="ti in chat.tiers" :key="ti.tier" :value="ti.tier">
        {{ labelMap[ti.tier] ?? ti.tier }}
      </option>
    </select>
    <component :is="currentIcon" class="pointer-events-none absolute right-1.5 top-1/2 size-3 -translate-y-1/2 text-muted-foreground" />
  </div>
</template>
