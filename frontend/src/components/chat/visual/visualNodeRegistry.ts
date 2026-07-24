import type {Component} from 'vue'
import type {VisualContentNode} from '@/lib/visuals/types'
import CalloutBlock from './blocks/CalloutBlock.vue'
import EvidenceBlock from './blocks/EvidenceBlock.vue'
import ListBlock from './blocks/ListBlock.vue'
import MetricBlock from './blocks/MetricBlock.vue'
import PlotBlock from './blocks/PlotBlock.vue'
import TableBlock from './blocks/TableBlock.vue'

const renderers: Record<VisualContentNode['type'], Component> = {
  metric: MetricBlock,
  list: ListBlock,
  callout: CalloutBlock,
  evidence: EvidenceBlock,
  plot: PlotBlock,
  table: TableBlock,
}

export function visualNodeRenderer(type: VisualContentNode['type']): Component {
  return renderers[type]
}
