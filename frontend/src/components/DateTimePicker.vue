<script setup lang="ts">
import {computed, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {CalendarIcon} from 'lucide-vue-next'
import {CalendarDate, type DateValue} from '@internationalized/date'
import {Calendar} from '@/components/ui/calendar'
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover'
import {Button} from '@/components/ui/button'
import {Input} from '@/components/ui/input'

const props = defineProps<{
  modelValue?: string
  placeholder?: string
}>()

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const { t } = useI18n()

const open = ref(false)
const hour = ref('00')
const minute = ref('00')
const second = ref('00')

const calendarValue = ref<CalendarDate | undefined>()

watch(() => props.modelValue, (val) => {
  if (!val) {
    calendarValue.value = undefined
    hour.value = '00'
    minute.value = '00'
    second.value = '00'
    return
  }
  const d = new Date(val)
  if (isNaN(d.getTime())) {
      return
  }
  calendarValue.value = new CalendarDate(d.getFullYear(), d.getMonth() + 1, d.getDate())
  hour.value = String(d.getHours()).padStart(2, '0')
  minute.value = String(d.getMinutes()).padStart(2, '0')
  second.value = String(d.getSeconds()).padStart(2, '0')
}, { immediate: true })

function onDateSelect(date: DateValue | undefined) {
  // The calendar is date-only; normalize whatever DateValue subtype it emits to a CalendarDate.
  calendarValue.value = date ? new CalendarDate(date.year, date.month, date.day) : undefined
  emitValue()
}

function onTimeChange() {
  if (calendarValue.value) {
    emitValue()
  }
}

function emitValue() {
  if (!calendarValue.value) {
    emit('update:modelValue', '')
    return
  }
  const y = calendarValue.value.year
  const m = String(calendarValue.value.month).padStart(2, '0')
  const d = String(calendarValue.value.day).padStart(2, '0')
  const h = clampTime(hour.value, 23)
  const mi = clampTime(minute.value, 59)
  const s = clampTime(second.value, 59)
    // Need timezone
  emit('update:modelValue', `${y}-${m}-${d}T${h}:${mi}:${s}+08:00`)
}

function clampTime(val: string, max: number): string {
  const n = Math.min(Math.max(0, parseInt(val) || 0), max)
  return String(n).padStart(2, '0')
}

function setNow() {
  const now = new Date()
  calendarValue.value = new CalendarDate(now.getFullYear(), now.getMonth() + 1, now.getDate())
  hour.value = String(now.getHours()).padStart(2, '0')
  minute.value = String(now.getMinutes()).padStart(2, '0')
  second.value = String(now.getSeconds()).padStart(2, '0')
  emitValue()
}

const displayText = computed(() => {
  if (!calendarValue.value) {
      return ''
  }
  const y = calendarValue.value.year
  const m = String(calendarValue.value.month).padStart(2, '0')
  const d = String(calendarValue.value.day).padStart(2, '0')
  const h = clampTime(hour.value, 23)
  const mi = clampTime(minute.value, 59)
  const s = clampTime(second.value, 59)
  return `${y}-${m}-${d} ${h}:${mi}:${s}`
})
</script>

<template>
  <Popover v-model:open="open">
    <PopoverTrigger as-child>
      <Button
        variant="outline"
        class="w-full justify-start text-left font-normal"
        :class="{ 'text-muted-foreground': !displayText }"
      >
        <CalendarIcon class="mr-2 size-4" />
        {{ displayText || placeholder || t('trade.dateHint') }}
      </Button>
    </PopoverTrigger>
    <PopoverContent class="w-auto p-0" align="start">
      <Calendar
        :model-value="calendarValue"
        @update:model-value="onDateSelect"
      />
      <div class="border-t px-3 py-2">
        <div class="flex items-center gap-1">
          <Input
            v-model="hour"
            class="h-8 w-12 text-center tabular-nums"
            maxlength="2"
            @change="onTimeChange"
          />
          <span class="text-muted-foreground">:</span>
          <Input
            v-model="minute"
            class="h-8 w-12 text-center tabular-nums"
            maxlength="2"
            @change="onTimeChange"
          />
          <span class="text-muted-foreground">:</span>
          <Input
            v-model="second"
            class="h-8 w-12 text-center tabular-nums"
            maxlength="2"
            @change="onTimeChange"
          />
          <Button variant="ghost" size="sm" class="ml-auto text-xs" @click="setNow">
            {{ t('common.now') }}
          </Button>
        </div>
      </div>
    </PopoverContent>
  </Popover>
</template>
