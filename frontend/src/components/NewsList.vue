<script setup lang="ts">
import {ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {RouterLink} from 'vue-router'
import type {RouteLocationRaw} from 'vue-router'
import {ChevronDown, ExternalLink} from 'lucide-vue-next'
import type {NewsItem} from '@/lib/types'

const props = defineProps<{
  items: NewsItem[]
  title?: string
  moreTo?: RouteLocationRaw
  moreLabel?: string
  emptyText?: string
}>()

const { t } = useI18n()
const expanded = ref<Set<number>>(new Set())

function toggle(i: number) {
  if (expanded.value.has(i)) {
    expanded.value.delete(i)
  } else {
    expanded.value.add(i)
  }
}
</script>

<template>
  <div>
    <div class="mb-2">
      <div class="flex items-center justify-between gap-3">
        <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          {{ title ?? t('instrument.recentNews') }}
        </span>
        <RouterLink
          v-if="moreTo"
          :to="moreTo"
          class="text-xs font-medium text-primary hover:underline"
        >
          {{ moreLabel ?? t('common.viewMore') }}
        </RouterLink>
      </div>
    </div>
    <div class="space-y-px">
      <div
        v-for="(n, i) in items"
        :key="i"
        class="rounded-lg transition-colors"
        :class="expanded.has(i) ? 'bg-accent' : 'row-hover'"
      >
        <div class="flex w-full items-start gap-2 px-2 py-2.5">
          <component
            :is="n.id ? RouterLink : 'div'"
            :to="n.id ? { name: 'news-detail', params: { id: n.id } } : undefined"
            class="min-w-0 flex-1 text-left"
          >
            <div class="text-base font-medium leading-snug text-foreground hover:underline">{{ n.title }}</div>
            <div class="mt-0.5 flex items-center gap-1.5 text-xs text-muted-foreground">
              <span>{{ n.source }}</span>
              <span v-if="n.publishedAt">·</span>
              <span>{{ n.publishedAt }}</span>
            </div>
          </component>
          <button
            class="hover-surface mt-1 shrink-0 rounded p-0.5"
            @click="toggle(i)"
          >
            <ChevronDown
              class="size-3.5 text-muted-foreground transition-transform"
              :class="{ 'rotate-180': expanded.has(i) }"
            />
          </button>
        </div>

        <Transition name="expand">
          <div v-if="expanded.has(i)" class="px-2 pb-2.5">
            <p class="text-sm leading-relaxed text-muted-foreground">{{ n.summary }}</p>
            <div class="mt-2 flex gap-3">
              <RouterLink
                v-if="n.id"
                :to="{ name: 'news-detail', params: { id: n.id } }"
                class="text-xs font-medium text-primary hover:underline"
              >
                {{ t('instrument.viewFullDetails') }} →
              </RouterLink>
              <a
                v-if="n.url"
                :href="n.url"
                target="_blank"
                rel="noopener"
                class="inline-flex items-center gap-1 text-xs font-medium text-muted-foreground hover:text-foreground"
                @click.stop
              >
                {{ t('news.source') }}
                <ExternalLink class="size-3" />
              </a>
            </div>
          </div>
        </Transition>
      </div>
      <p v-if="!items.length" class="py-6 text-center text-sm text-muted-foreground">
        {{ emptyText ?? t('news.empty') }}
      </p>
    </div>
  </div>
</template>

<style scoped>
.expand-enter-active,
.expand-leave-active {
  transition: all 0.2s ease;
  overflow: hidden;
}
.expand-enter-from,
.expand-leave-to {
  opacity: 0;
  max-height: 0;
  padding-top: 0;
  padding-bottom: 0;
}
.expand-enter-to,
.expand-leave-from {
  opacity: 1;
  max-height: 200px;
}
</style>
