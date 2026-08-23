<script setup lang="ts">
import { computed, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { Eye, EyeOff } from "lucide-vue-next";
import { Input } from "@/components/ui/input";

defineOptions({ inheritAttrs: false });

const model = defineModel<string>({ required: true });
const { t } = useI18n();
const visible = shallowRef(false);

const inputType = computed(() => (visible.value ? "text" : "password"));
const visibilityLabel = computed(() => (visible.value ? t("auth.hidePassword") : t("auth.showPassword")));

function toggleVisibility() {
    visible.value = !visible.value;
}
</script>

<template>
  <div class="relative">
    <Input v-bind="$attrs" v-model="model" :type="inputType" class="pr-9" />
    <button
      type="button"
      class="hover-surface absolute right-1 top-1/2 flex size-7 -translate-y-1/2 items-center justify-center rounded-md text-muted-foreground"
      :aria-label="visibilityLabel"
      :title="visibilityLabel"
      @click="toggleVisibility"
    >
      <EyeOff v-if="visible" class="size-3.5" />
      <Eye v-else class="size-3.5" />
    </button>
  </div>
</template>
