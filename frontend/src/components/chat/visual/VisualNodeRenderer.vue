<script setup lang="ts">
import { computed, onErrorCaptured, ref, watch } from "vue";
import { isVisualLayoutNode, type VisualGroupStrategy, type VisualNode } from "@/lib/visuals/types";
import { visualNodeRenderer } from "./visualNodeRegistry";
import VisualFallbackBlock from "./blocks/VisualFallbackBlock.vue";

const props = defineProps<{
    node: VisualNode;
}>();

const renderError = ref(false);

watch(
    () => props.node,
    () => {
        renderError.value = false;
    },
);

onErrorCaptured(() => {
    renderError.value = true;
    return false;
});

const contentRenderer = computed(() => (isVisualLayoutNode(props.node) ? null : visualNodeRenderer(props.node.type)));

const groupStrategy = computed<VisualGroupStrategy>(() => {
    if (props.node.type !== "group" || props.node.strategy !== "auto") {
        return props.node.type === "group" ? props.node.strategy : "auto";
    }
    if (props.node.children.every((child) => child.type === "metric")) {
        return "matrix";
    }
    if (props.node.children.length === 2 && props.node.children.every((child) => !wideNode(child))) {
        return "compare";
    }
    return "flow";
});

const groupClass = computed(
    () =>
        ({
            flow: "flex flex-col gap-4",
            compare: "grid grid-cols-2 items-stretch gap-4 max-sm:grid-cols-1 [&>*]:h-full",
            focus: "grid items-start gap-4",
            matrix: "grid grid-cols-[repeat(auto-fit,minmax(min(100%,12rem),1fr))] items-stretch gap-4 [&>*]:h-full",
            auto: "flex flex-col gap-4",
        })[groupStrategy.value],
);

function wideNode(node: VisualNode): boolean {
    return (
        node.type === "plot" ||
        node.type === "table" ||
        node.type === "timeline" ||
        node.type === "steps" ||
        node.type === "flow" ||
        node.type === "sankey" ||
        node.type === "sunburst" ||
        node.type === "chord" ||
        node.type === "network" ||
        node.type === "parallel" ||
        node.type === "interval-flow" ||
        node.type === "hierarchy" ||
        node.type === "group"
    );
}
</script>

<template>
  <VisualFallbackBlock v-if="renderError" :node="{ type: 'fallback' }" />
  <div
    v-else-if="node.type === 'group' && groupStrategy === 'focus'"
    class="grid min-w-0 grid-cols-[minmax(0,3fr)_minmax(14rem,2fr)] items-start gap-4 max-sm:grid-cols-1"
  >
    <VisualNodeRenderer v-if="node.children[0]" :node="node.children[0]" />
    <div class="flex min-w-0 flex-col gap-4">
      <VisualNodeRenderer v-for="(child, index) in node.children.slice(1)" :key="index" :node="child" />
    </div>
  </div>
  <div v-else-if="node.type === 'group'" class="min-w-0" :class="groupClass">
    <VisualNodeRenderer v-for="(child, index) in node.children" :key="index" :node="child" />
  </div>
  <component :is="contentRenderer" v-else :node="node" />
</template>
