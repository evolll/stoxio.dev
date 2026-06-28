<script setup lang="ts">
// Renders one assistant message: prose with inline directive widgets. The model embeds widgets via
// ```directive fenced JSON blocks; we split the text into ordered markdown / directive segments and
// render each in place, so a chart lands exactly where the model put it. Streaming-safe: an unclosed
// trailing fence is withheld by the parser until it completes.
import {computed} from 'vue'
import {parseMessageSegments} from '@/lib/directives'
import type {DiagramEdge, DiagramNode, DirectiveSnapshot, StepItem, TimelineItem} from '@/lib/types'
import MarkdownText from '@/components/MarkdownText.vue'
import ChartCard from '@/components/chat/ChartCard.vue'
import InstrumentCard from '@/components/chat/InstrumentCard.vue'
import PortfolioCard from '@/components/chat/PortfolioCard.vue'
import CalendarCard from '@/components/chat/CalendarCard.vue'
import CompareCard from '@/components/chat/CompareCard.vue'
import TimelineCard from '@/components/chat/TimelineCard.vue'
import StepsCard from '@/components/chat/StepsCard.vue'
import DiagramCard from '@/components/chat/DiagramCard.vue'

const props = defineProps<{
  text: string
  snapshots?: Map<number, DirectiveSnapshot>
}>()

const emit = defineEmits<{
  open: [instrumentId: string]
  openPortfolio: []
  openLink: [link: string]
}>()

const segments = computed(() => parseMessageSegments(props.text))

function snapshotAt(segmentIndex: number): DirectiveSnapshot | undefined {
  let directiveIndex = -1
  for (let i = 0; i <= segmentIndex; i += 1) {
    if (segments.value[i]?.kind === 'directive') {
      directiveIndex += 1
    }
  }
  return props.snapshots?.get(directiveIndex)
}

function asString(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function asStringArray(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === 'string') : []
}

// Object arrays carried by by-value directives (timeline items, steps). Filters to plain objects so a
// malformed directive degrades to an empty widget instead of throwing in the child component.
function asArray<T>(value: unknown): T[] {
  return Array.isArray(value) ? (value.filter((v) => v && typeof v === 'object') as T[]) : []
}

function asNumber(value: unknown): number | undefined {
  return typeof value === 'number' ? value : undefined
}
</script>

<template>
  <div class="space-y-3">
    <template v-for="(seg, i) in segments" :key="i">
      <MarkdownText
        v-if="seg.kind === 'markdown'"
        :source="seg.text"
      />
      <template v-else>
        <ChartCard
          v-if="seg.directive.type === 'chart'"
          :instrument-id="asString(seg.directive.instrumentId)"
          :period="asString(seg.directive.period) || '3m'"
          :snapshot="snapshotAt(i)"
          @open="emit('open', $event)"
        />
        <InstrumentCard
          v-else-if="seg.directive.type === 'instrument'"
          :instrument-id="asString(seg.directive.instrumentId)"
          :snapshot="snapshotAt(i)"
        />
        <PortfolioCard
          v-else-if="seg.directive.type === 'portfolio'"
          :snapshot="snapshotAt(i)"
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
          :snapshot="snapshotAt(i)"
          @open="emit('open', $event)"
        />
        <TimelineCard
          v-else-if="seg.directive.type === 'timeline'"
          :items="asArray<TimelineItem>(seg.directive.items)"
          @open-link="emit('openLink', $event)"
        />
        <StepsCard
          v-else-if="seg.directive.type === 'steps'"
          :items="asArray<StepItem>(seg.directive.items)"
          :current="asNumber(seg.directive.current)"
        />
        <DiagramCard
          v-else-if="seg.directive.type === 'diagram'"
          :title="asString(seg.directive.title)"
          :nodes="asArray<DiagramNode>(seg.directive.nodes)"
          :edges="asArray<DiagramEdge>(seg.directive.edges)"
        />
      </template>
    </template>
  </div>
</template>
