<script setup lang="ts">
import {computed} from 'vue'
import {ChevronLeft, ChevronRight} from 'lucide-vue-next'
import {useI18n} from 'vue-i18n'
import type {BoardMember, Page} from '@/lib/types'
import StockListItem from '@/components/StockListItem.vue'
import {Button} from '@/components/ui/button'
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip'

const props = defineProps<{
  result: Page<BoardMember> | null
  loading: boolean
}>()

const emit = defineEmits<{
  open: [instrumentId: string]
  selectPage: [page: number]
}>()

const {t} = useI18n()
const members = computed(() => props.result?.content ?? [])
const currentPage = computed(() => props.result?.page ?? 0)
const totalPages = computed(() => props.result?.totalPages ?? 0)
const hasPreviousPage = computed(() => currentPage.value > 0)
const hasNextPage = computed(() => currentPage.value + 1 < totalPages.value)
</script>

<template>
  <section>
    <div class="mb-2 flex min-h-8 items-center justify-between gap-3">
      <span class="text-[11px] font-semibold uppercase text-muted-foreground">
        {{ t('board.members') }}
      </span>
      <span v-if="result" class="text-xs tabular-nums text-muted-foreground">
        {{ result.total }}
      </span>
    </div>

    <div v-if="loading" class="space-y-2">
      <div v-for="index in 6" :key="index" class="skeleton h-14 rounded-lg" />
    </div>

    <template v-else-if="members.length">
      <StockListItem
        v-for="member in members"
        :key="member.instrumentId"
        :instrument-id="member.instrumentId"
        :name="member.name ?? undefined"
        :price="member.last"
        :change-percent="member.changePercent"
        @click="emit('open', member.instrumentId)"
      />

      <div v-if="totalPages > 1" class="mt-4 flex min-h-9 items-center justify-center gap-3">
        <Tooltip>
          <TooltipTrigger as-child>
            <Button
              variant="ghost"
              size="icon"
              :disabled="!hasPreviousPage"
              @click="emit('selectPage', currentPage - 1)"
            >
              <ChevronLeft class="size-4" />
              <span class="sr-only">{{ t('common.previousPage') }}</span>
            </Button>
          </TooltipTrigger>
          <TooltipContent>{{ t('common.previousPage') }}</TooltipContent>
        </Tooltip>

        <span class="min-w-24 text-center text-xs tabular-nums text-muted-foreground">
          {{ t('common.pageInfo', {page: currentPage + 1, total: totalPages}) }}
        </span>

        <Tooltip>
          <TooltipTrigger as-child>
            <Button
              variant="ghost"
              size="icon"
              :disabled="!hasNextPage"
              @click="emit('selectPage', currentPage + 1)"
            >
              <ChevronRight class="size-4" />
              <span class="sr-only">{{ t('common.nextPage') }}</span>
            </Button>
          </TooltipTrigger>
          <TooltipContent>{{ t('common.nextPage') }}</TooltipContent>
        </Tooltip>
      </div>
    </template>

    <p v-else class="py-8 text-center text-sm text-muted-foreground">
      {{ t('board.noMembers') }}
    </p>
  </section>
</template>
