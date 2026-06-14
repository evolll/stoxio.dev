<script setup lang="ts">
// Renders one assistant message: prose with inline directive widgets. The model embeds widgets via
// ```directive fenced JSON blocks; we split the text into ordered markdown / directive segments and
// render each in place, so a chart lands exactly where the model put it. Streaming-safe: an unclosed
// trailing fence is withheld by the parser until it completes.
import { computed } from 'vue'
import { parseMessageSegments } from '@/lib/directives'
import { renderMarkdown } from '@/lib/markdown'
import ChartCard from '@/components/chat/ChartCard.vue'
import InstrumentCard from '@/components/chat/InstrumentCard.vue'
import PortfolioCard from '@/components/chat/PortfolioCard.vue'
import CalendarCard from '@/components/chat/CalendarCard.vue'
import CompareCard from '@/components/chat/CompareCard.vue'

const props = defineProps<{
  text: string
}>()

const emit = defineEmits<{
  open: [instrumentId: string]
  openPortfolio: []
}>()

const segments = computed(() => parseMessageSegments(props.text))

function asString(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function asStringArray(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === 'string') : []
}
</script>

<template>
  <div class="space-y-3">
    <template v-for="(seg, i) in segments" :key="i">
      <div
        v-if="seg.kind === 'markdown'"
        class="chat-md text-base leading-relaxed text-foreground"
        v-html="renderMarkdown(seg.text)"
      />
      <template v-else>
        <ChartCard
          v-if="seg.directive.type === 'chart'"
          :instrument-id="asString(seg.directive.instrumentId)"
          :period="asString(seg.directive.period) || '3m'"
          @open="emit('open', $event)"
        />
        <InstrumentCard
          v-else-if="seg.directive.type === 'instrument'"
          :instrument-id="asString(seg.directive.instrumentId)"
          @open="emit('open', $event)"
        />
        <PortfolioCard
          v-else-if="seg.directive.type === 'portfolio'"
          @open-portfolio="emit('openPortfolio')"
        />
        <CalendarCard
          v-else-if="seg.directive.type === 'calendar'"
          :instrument-id="asString(seg.directive.instrumentId)"
          @open="emit('open', $event)"
        />
        <CompareCard
          v-else-if="seg.directive.type === 'compare'"
          :instrument-ids="asStringArray(seg.directive.instrumentIds)"
          :period="asString(seg.directive.period) || '3m'"
          @open="emit('open', $event)"
        />
      </template>
    </template>
  </div>
</template>
