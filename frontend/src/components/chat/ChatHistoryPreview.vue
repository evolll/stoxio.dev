<script setup lang="ts">
// Read-only history preview using the exact turn construction and segment rendering used by the
// normal chat panel. Admin pages use this component so previews cannot drift from the real chat UI.
import { computed } from "vue";
import { buildTurnsFromHistory, groupResponse } from "@/lib/chatHistoryModel";
import type { ChatMessageView } from "@/lib/types";
import ChatMessageBubble from "@/components/chat/ChatMessageBubble.vue";
import DirectiveRenderer from "@/components/chat/DirectiveRenderer.vue";
import AgentProcessGroup from "@/components/chat/AgentProcessGroup.vue";
import AskForm from "@/components/chat/AskForm.vue";

const props = defineProps<{
    history: ChatMessageView[];
}>();

defineEmits<{
    open: [instrumentId: string];
    openPortfolio: [];
    openLink: [link: string];
}>();

const turns = computed(() => buildTurnsFromHistory(props.history));

function activeVersion(turn: (typeof turns.value)[number]) {
    return turn.versions[turn.active];
}
</script>

<template>
  <div class="space-y-4">
    <div v-for="(turn, turnIndex) in turns" :key="turnIndex">
      <ChatMessageBubble role="user" :text="activeVersion(turn).userText" />
      <div class="mt-2 space-y-3">
        <template v-for="(segment, segmentIndex) in groupResponse(activeVersion(turn).response)" :key="segmentIndex">
          <DirectiveRenderer
            v-if="segment.kind === 'text'"
            :text="segment.text"
            @open="$emit('open', $event)"
            @open-portfolio="$emit('openPortfolio')"
            @open-link="$emit('openLink', $event)"
          />
          <AskForm
            v-else-if="segment.kind === 'ask'"
            :ask-id="segment.ask.askId"
            :questions="segment.ask.questions"
            :answers="segment.ask.answers"
            :pending="true"
          />
          <AgentProcessGroup v-else :steps="segment.steps" :running="false" />
        </template>
      </div>
    </div>
  </div>
</template>
