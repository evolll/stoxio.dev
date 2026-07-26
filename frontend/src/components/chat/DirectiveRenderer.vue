<script setup lang="ts">
// Renders one assistant message: prose with inline directive widgets. The model embeds widgets via
// ```directive fenced YAML documents; we split the text into ordered markdown / directive segments and
// render each in place, so a chart lands exactly where the model put it. Streaming-safe: an unclosed
// trailing fence is withheld by the parser until it completes.
import {computed} from 'vue'
import {parseMessageSegments} from '@/lib/directives'
import type {DirectiveSnapshot} from '@/lib/types'
import MarkdownText from '@/components/MarkdownText.vue'
import DirectiveFallback from '@/components/chat/DirectiveFallback.vue'
import ChartCard from '@/components/chat/ChartCard.vue'
import InstrumentCard from '@/components/chat/InstrumentCard.vue'
import PortfolioCard from '@/components/chat/PortfolioCard.vue'
import CalendarCard from '@/components/chat/CalendarCard.vue'
import CompareCard from '@/components/chat/CompareCard.vue'
import TimelineCard from '@/components/chat/TimelineCard.vue'
import StepsCard from '@/components/chat/StepsCard.vue'
import DiagramCard from '@/components/chat/DiagramCard.vue'
import VisualRenderer from '@/components/chat/visual/VisualRenderer.vue'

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
</script>

<template>
  <div class="space-y-3">
    <template v-for="(seg, i) in segments" :key="i">
      <MarkdownText
        v-if="seg.kind === 'markdown'"
        :source="seg.text"
        class="assistant-prose w-full"
      />
      <DirectiveFallback
        v-else-if="seg.kind === 'invalid-directive'"
        :title="seg.title"
      />
      <template v-else>
        <ChartCard
          v-if="seg.directive.type === 'chart'"
          :instrument-id="seg.directive.instrumentId"
          :period="seg.directive.period || '3m'"
          :snapshot="snapshotAt(i)"
          @open="emit('open', $event)"
        />
        <InstrumentCard
          v-else-if="seg.directive.type === 'instrument'"
          :instrument-id="seg.directive.instrumentId"
          :snapshot="snapshotAt(i)"
        />
        <PortfolioCard
          v-else-if="seg.directive.type === 'portfolio'"
          :snapshot="snapshotAt(i)"
          @open-portfolio="emit('openPortfolio')"
        />
        <CalendarCard
          v-else-if="seg.directive.type === 'calendar'"
          :instrument-id="seg.directive.instrumentId"
          :snapshot="snapshotAt(i)"
          @open="emit('open', $event)"
        />
        <CompareCard
          v-else-if="seg.directive.type === 'compare'"
          :instrument-ids="seg.directive.instrumentIds"
          :period="seg.directive.period || '3m'"
          :snapshot="snapshotAt(i)"
          @open="emit('open', $event)"
        />
        <TimelineCard
          v-else-if="seg.directive.type === 'timeline'"
          :items="seg.directive.items"
          @open-link="emit('openLink', $event)"
        />
        <StepsCard
          v-else-if="seg.directive.type === 'steps'"
          :items="seg.directive.items"
          :current="seg.directive.current"
        />
        <DiagramCard
          v-else-if="seg.directive.type === 'diagram'"
          :title="seg.directive.title"
          :nodes="seg.directive.nodes"
          :edges="seg.directive.edges"
        />
        <VisualRenderer
          v-else-if="seg.directive.type === 'visual'"
          :directive="seg.directive"
        />
      </template>
    </template>
  </div>
</template>
