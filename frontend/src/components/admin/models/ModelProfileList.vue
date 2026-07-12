<script setup lang="ts">
import {computed, shallowRef} from 'vue'
import {useI18n} from 'vue-i18n'
import {Brain, GripVertical, Pencil, Power, Sparkles, Star, Trash2} from 'lucide-vue-next'
import type {AdminAiModelVo} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip'

const props = defineProps<{
  models: AdminAiModelVo[]
  busy: boolean
}>()

const emit = defineEmits<{
  edit: [model: AdminAiModelVo]
  setDefault: [model: AdminAiModelVo]
  setEnabled: [model: AdminAiModelVo, enabled: boolean]
  disable: [model: AdminAiModelVo]
  reorder: [resourceIds: string[]]
}>()

const {locale, t} = useI18n()
const draggingId = shallowRef<string | null>(null)
const dropTargetId = shallowRef<string | null>(null)

const orderedModels = computed(() => [...props.models].sort((left, right) => left.order - right.order))

function labelFor(model: AdminAiModelVo): string {
  return model.labels[locale.value] ?? model.labels.en ?? Object.values(model.labels)[0] ?? model.connection.modelName
}

function reasoningLabel(model: AdminAiModelVo): string {
  return model.execution.reasoningEffort || t('admin.modelsProviderDefault')
}

function onDragStart(event: DragEvent, model: AdminAiModelVo) {
  if (props.busy) {
    event.preventDefault()
    return
  }
  draggingId.value = model.resourceId
  event.dataTransfer?.setData('text/plain', model.resourceId)
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
  }
}

function onDragOver(event: DragEvent, model: AdminAiModelVo) {
  if (props.busy) {
    return
  }
  event.preventDefault()
  if (draggingId.value !== model.resourceId) {
    dropTargetId.value = model.resourceId
  }
}

function onDrop(event: DragEvent, target: AdminAiModelVo) {
  if (props.busy) {
    resetDragState()
    return
  }
  event.preventDefault()
  const sourceId = draggingId.value ?? event.dataTransfer?.getData('text/plain')
  resetDragState()
  if (!sourceId || sourceId === target.resourceId) {
    return
  }
  const resourceIds = orderedModels.value.map((model) => model.resourceId)
  const sourceIndex = resourceIds.indexOf(sourceId)
  const targetIndex = resourceIds.indexOf(target.resourceId)
  if (sourceIndex < 0 || targetIndex < 0) {
    return
  }
  resourceIds.splice(sourceIndex, 1)
  resourceIds.splice(targetIndex, 0, sourceId)
  emit('reorder', resourceIds)
}

function resetDragState() {
  draggingId.value = null
  dropTargetId.value = null
}
</script>

<template>
  <div class="space-y-2">
    <div
      v-for="model in orderedModels"
      :key="model.resourceId"
      draggable="true"
      class="grid gap-3 rounded-lg border border-border/60 bg-background p-3 transition-colors sm:grid-cols-[auto_minmax(0,1fr)_auto] sm:items-center"
      :class="[
        draggingId === model.resourceId ? 'opacity-50' : '',
        dropTargetId === model.resourceId ? 'border-primary bg-primary/5' : '',
      ]"
      @dragstart="onDragStart($event, model)"
      @dragover="onDragOver($event, model)"
      @drop="onDrop($event, model)"
      @dragend="resetDragState"
    >
      <div class="flex items-start gap-2 sm:items-center">
        <span class="mt-0.5 cursor-grab text-muted-foreground active:cursor-grabbing sm:mt-0" :title="t('admin.modelsReorder')">
          <GripVertical class="size-4" />
        </span>
        <span class="flex size-8 shrink-0 items-center justify-center rounded-md bg-primary/10 text-primary">
          <Sparkles class="size-4" />
        </span>
      </div>

      <div class="min-w-0">
        <div class="flex flex-wrap items-center gap-2">
          <span class="truncate text-base font-medium text-foreground">{{ labelFor(model) }}</span>
          <Badge v-if="model.isDefault" variant="secondary" class="text-xs">{{ t('admin.modelsDefault') }}</Badge>
          <Badge :variant="model.enabled ? 'outline' : 'secondary'" class="text-xs">
            {{ model.enabled ? t('admin.modelsEnabled') : t('admin.modelsDisabled') }}
          </Badge>
        </div>
        <div class="mt-1 grid gap-x-4 gap-y-1 text-sm text-muted-foreground sm:grid-cols-3">
          <span class="truncate">{{ model.connection.modelName }} / {{ model.connection.provider }}</span>
          <span class="truncate">{{ model.connection.baseUrl }}</span>
          <span class="flex items-center gap-1 tabular-nums">
            <Brain class="size-3.5 shrink-0" />
            {{ model.execution.contextWindow.toLocaleString() }} / {{ reasoningLabel(model) }}
          </span>
        </div>
      </div>

      <div class="flex items-center justify-end gap-1">
        <Tooltip>
          <TooltipTrigger as-child>
            <button
              type="button"
              class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground disabled:opacity-40"
              :aria-label="t('admin.edit')"
              :disabled="busy"
              @click="emit('edit', model)"
            >
              <Pencil class="size-3.5" />
            </button>
          </TooltipTrigger>
          <TooltipContent>{{ t('admin.edit') }}</TooltipContent>
        </Tooltip>

        <Tooltip v-if="!model.isDefault">
          <TooltipTrigger as-child>
            <button
              type="button"
              class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground disabled:opacity-40"
              :aria-label="t('admin.modelsSetDefault')"
              :disabled="busy || !model.enabled"
              @click="emit('setDefault', model)"
            >
              <Star class="size-3.5" />
            </button>
          </TooltipTrigger>
          <TooltipContent>{{ t('admin.modelsSetDefault') }}</TooltipContent>
        </Tooltip>

        <Tooltip>
          <TooltipTrigger as-child>
            <button
              type="button"
              class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground disabled:opacity-40"
              :aria-label="model.enabled ? t('admin.modelsDisable') : t('admin.modelsEnable')"
              :disabled="busy || model.isDefault"
              @click="emit('setEnabled', model, !model.enabled)"
            >
              <Power class="size-3.5" />
            </button>
          </TooltipTrigger>
          <TooltipContent>{{ model.enabled ? t('admin.modelsDisable') : t('admin.modelsEnable') }}</TooltipContent>
        </Tooltip>

        <Tooltip v-if="model.enabled && !model.isDefault">
          <TooltipTrigger as-child>
            <button
              type="button"
              class="hover-surface flex size-8 items-center justify-center rounded-md text-muted-foreground disabled:opacity-40"
              :aria-label="t('admin.announcement.delete')"
              :disabled="busy"
              @click="emit('disable', model)"
            >
              <Trash2 class="size-3.5" />
            </button>
          </TooltipTrigger>
          <TooltipContent>{{ t('admin.announcement.delete') }}</TooltipContent>
        </Tooltip>
      </div>
    </div>
  </div>
</template>
