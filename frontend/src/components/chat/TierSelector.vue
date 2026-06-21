<script setup lang="ts">
import {computed} from 'vue'
import {useChatStore} from '@/stores/chat'
import {useI18n} from 'vue-i18n'
import {ChevronDown, Sparkles, Zap} from 'lucide-vue-next'
import type {Component} from 'vue'
import type {HTMLAttributes} from 'vue'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
} from '@/components/ui/select'

defineProps<{ class?: HTMLAttributes['class'] }>()

const chat = useChatStore()
const {t} = useI18n()

const iconMap: Record<string, Component> = {
  FREE: Zap,
  STANDARD: Sparkles,
  PRO: Sparkles,
}

function labelFor(tier: string): string {
  switch (tier) {
    case 'FREE':
      return t('model.tierFree')
    case 'STANDARD':
      return t('model.tierStandard')
    case 'PRO':
      return t('model.tierPro')
    default:
      return tier
  }
}

const selectedTier = computed(() => chat.tiers.find((item) => item.tier === chat.tier) ?? chat.tiers[0])
const currentIcon = computed(() => iconMap[chat.tier] ?? Zap)
const currentLabel = computed(() => selectedTier.value ? labelFor(selectedTier.value.tier) : labelFor(chat.tier))
</script>

<template>
  <Select v-if="chat.tiers.length > 1" v-model="chat.tier" :class="$attrs.class">
    <SelectTrigger
      class="group h-full min-w-[7.75rem] gap-2 rounded-xl border border-border/60 bg-background/80 px-2.5 py-1.5 text-left shadow-xl backdrop-blur-xl transition-[border-color,background-color] hover:border-primary/40 hover:bg-background/90 focus:ring-1 focus:ring-primary/20 [&>svg]:hidden"
    >
      <span class="flex min-w-0 items-center gap-2">
        <span class="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary ring-1 ring-primary/15 transition-colors group-hover:bg-primary/15">
          <component :is="currentIcon" class="size-3.5" />
        </span>
        <span class="hidden min-w-0 flex-col leading-none sm:flex">
          <span class="text-[9px] font-medium uppercase tracking-wide text-muted-foreground/70">
            {{ t('model.selectorLabel') }}
          </span>
          <span class="mt-0.5 truncate text-xs font-semibold text-foreground">{{ currentLabel }}</span>
        </span>
        <span class="truncate text-xs font-semibold text-foreground sm:hidden">{{ currentLabel }}</span>
        <ChevronDown class="ml-auto size-3.5 shrink-0 text-muted-foreground transition-transform group-data-[state=open]:rotate-180" />
      </span>
    </SelectTrigger>
    <SelectContent class="min-w-48">
      <SelectItem v-for="ti in chat.tiers" :key="ti.tier" :value="ti.tier">
        <span class="flex items-center gap-2">
          <span class="flex size-7 items-center justify-center rounded-md bg-muted text-muted-foreground">
            <component :is="iconMap[ti.tier] ?? Zap" class="size-3.5" />
          </span>
          <span class="flex min-w-0 flex-col">
            <span class="text-sm font-medium text-foreground">{{ labelFor(ti.tier) }}</span>
          </span>
        </span>
      </SelectItem>
    </SelectContent>
  </Select>
</template>
