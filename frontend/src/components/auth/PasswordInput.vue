<script setup lang="ts">
import {computed, shallowRef} from 'vue'
import {useI18n} from 'vue-i18n'
import {Eye, EyeOff} from 'lucide-vue-next'
import {Button} from '@/components/ui/button'
import {Input} from '@/components/ui/input'

defineOptions({inheritAttrs: false})

const model = defineModel<string>({required: true})
const {t} = useI18n()
const visible = shallowRef(false)

const inputType = computed(() => visible.value ? 'text' : 'password')
const visibilityLabel = computed(() =>
  visible.value ? t('auth.hidePassword') : t('auth.showPassword')
)

function toggleVisibility() {
  visible.value = !visible.value
}
</script>

<template>
  <div class="relative">
    <Input v-bind="$attrs" v-model="model" :type="inputType" class="pr-10" />
    <Button
      type="button"
      variant="ghost"
      size="icon-sm"
      class="absolute right-0 top-0 size-9"
      :aria-label="visibilityLabel"
      :title="visibilityLabel"
      @click="toggleVisibility"
    >
      <EyeOff v-if="visible" class="size-4" />
      <Eye v-else class="size-4" />
    </Button>
  </div>
</template>
