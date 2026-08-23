<script setup lang="ts">
import { onBeforeUnmount, onMounted, shallowRef, useTemplateRef } from "vue";

const emit = defineEmits<{
    activate: [];
}>();

const root = useTemplateRef<HTMLElement>("root");
const active = shallowRef(false);
let observer: IntersectionObserver | null = null;

function activate() {
    if (active.value) {
        return;
    }
    active.value = true;
    emit("activate");
    observer?.disconnect();
    observer = null;
}

onMounted(() => {
    if (!root.value || typeof IntersectionObserver === "undefined") {
        activate();
        return;
    }
    observer = new IntersectionObserver(
        (entries) => {
            if (entries.some((entry) => entry.isIntersecting)) {
                activate();
            }
        },
        { rootMargin: "500px 0px" },
    );
    observer.observe(root.value);
});

onBeforeUnmount(() => observer?.disconnect());
</script>

<template>
  <div ref="root" class="deferred-content">
    <slot v-if="active" />
    <slot v-else name="placeholder" />
  </div>
</template>

<style scoped>
.deferred-content {
  min-height: 1px;
}
</style>
