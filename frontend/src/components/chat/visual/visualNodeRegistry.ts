import type { Component } from "vue";
import type { VisualContentNode } from "@/lib/visuals/types";
import CalloutBlock from "./blocks/CalloutBlock.vue";
import EvidenceBlock from "./blocks/EvidenceBlock.vue";
import FlowBlock from "./blocks/FlowBlock.vue";
import HierarchyBlock from "./blocks/HierarchyBlock.vue";
import ListBlock from "./blocks/ListBlock.vue";
import MarkdownAnnotationBlock from "./blocks/MarkdownAnnotationBlock.vue";
import MetricBlock from "./blocks/MetricBlock.vue";
import PlotBlock from "./blocks/PlotBlock.vue";
import ChordBlock from "./blocks/ChordBlock.vue";
import NetworkBlock from "./blocks/NetworkBlock.vue";
import ParallelBlock from "./blocks/ParallelBlock.vue";
import SankeyBlock from "./blocks/SankeyBlock.vue";
import StepsBlock from "./blocks/StepsBlock.vue";
import SunburstBlock from "./blocks/SunburstBlock.vue";
import TableBlock from "./blocks/TableBlock.vue";
import TimelineBlock from "./blocks/TimelineBlock.vue";
import VisualFallbackBlock from "./blocks/VisualFallbackBlock.vue";
import IntervalFlowBlock from "./blocks/IntervalFlowBlock.vue";

const renderers: Record<VisualContentNode["type"], Component> = {
    fallback: VisualFallbackBlock,
    metric: MetricBlock,
    list: ListBlock,
    markdown: MarkdownAnnotationBlock,
    callout: CalloutBlock,
    evidence: EvidenceBlock,
    flow: FlowBlock,
    "interval-flow": IntervalFlowBlock,
    hierarchy: HierarchyBlock,
    timeline: TimelineBlock,
    steps: StepsBlock,
    plot: PlotBlock,
    sankey: SankeyBlock,
    sunburst: SunburstBlock,
    chord: ChordBlock,
    network: NetworkBlock,
    parallel: ParallelBlock,
    table: TableBlock,
};

export function visualNodeRenderer(type: VisualContentNode["type"]): Component {
    return renderers[type];
}
