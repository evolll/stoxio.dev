<script setup lang="ts">
// Self-made editable time field (hour / minute / second) for the date-time picker. It is both a
// text input (type a number directly) and a dropdown (pick from a scrollable list). The list opens
// UPWARD (bottom-full): the time row sits at the very bottom of the date Popover, so a downward list
// would be clipped/unreachable — opening up uses the calendar's space above. Deliberately NOT a
// nested Popover: the list renders inline (absolute, no teleport) inside the parent PopoverContent's
// DOM subtree, so reka-ui never reads opening it as an outside-click that would close the date
// Popover. onClickOutside is scoped to this component's own root.
import { nextTick, ref, watch } from "vue";
import { onClickOutside } from "@vueuse/core";
import { ChevronDown } from "lucide-vue-next";

const props = defineProps<{
    modelValue: string;
    /** Largest valid value (23 for hours, 59 for minutes/seconds). */
    max: number;
    ariaLabel?: string;
}>();

const emit = defineEmits<{ "update:modelValue": [string] }>();

const root = ref<HTMLElement | null>(null);
const listEl = ref<HTMLElement | null>(null);
const open = ref(false);
// Local text mirrors modelValue so the user can type freely; committed (clamped/padded) on blur.
const text = ref(props.modelValue);

const options = Array.from({ length: props.max + 1 }, (_, i) => String(i).padStart(2, "0"));

watch(
    () => props.modelValue,
    (v) => {
        text.value = v;
    },
);

onClickOutside(root, () => {
    commit();
    open.value = false;
});

// Normalize whatever was typed to a clamped, zero-padded two-digit string and emit it.
function commit() {
    const n = parseInt(text.value, 10);
    const clamped = isNaN(n) ? 0 : Math.min(Math.max(0, n), props.max);
    const padded = String(clamped).padStart(2, "0");
    text.value = padded;
    if (padded !== props.modelValue) {
        emit("update:modelValue", padded);
    }
}

async function toggleList() {
    open.value = !open.value;
    if (open.value) {
        await nextTick();
        listEl.value?.querySelector('[data-selected="true"]')?.scrollIntoView({ block: "center" });
    }
}

function pick(value: string) {
    text.value = value;
    commit();
    open.value = false;
}

function onEnter() {
    commit();
    open.value = false;
}
</script>

<template>
  <div ref="root" class="relative">
    <div
      class="flex h-8 w-16 items-center rounded-md border border-border/60 pl-2 transition-colors focus-within:border-primary/50"
    >
      <input
        v-model="text"
        type="text"
        inputmode="numeric"
        maxlength="2"
        :aria-label="ariaLabel"
        class="w-full bg-transparent text-center text-sm tabular-nums outline-none"
        @focus="open = false"
        @blur="commit"
        @keydown.enter.prevent="onEnter"
        @keydown.down.prevent="toggleList"
      />
      <button
        type="button"
        tabindex="-1"
        class="hover-surface flex h-full items-center rounded-r-md px-1 text-muted-foreground"
        :aria-label="ariaLabel"
        @click="toggleList"
      >
        <ChevronDown class="size-3.5 shrink-0 opacity-50" />
      </button>
    </div>
    <div
      v-if="open"
      ref="listEl"
      class="absolute bottom-full left-0 z-50 mb-1 max-h-44 w-full overflow-y-auto rounded-md border border-border bg-popover p-1 shadow-md"
    >
      <button
        v-for="opt in options"
        :key="opt"
        type="button"
        :data-selected="opt === modelValue"
        class="cell-hover block w-full rounded px-2 py-1.5 text-center text-sm tabular-nums"
        :class="opt === modelValue ? 'bg-accent font-medium text-accent-foreground' : ''"
        @click="pick(opt)"
      >
        {{ opt }}
      </button>
    </div>
  </div>
</template>
