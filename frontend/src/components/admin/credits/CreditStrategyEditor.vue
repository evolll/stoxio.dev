<script setup lang="ts">
import {ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Pencil, Plus, Trash2} from 'lucide-vue-next'
import type {AiCreditStrategy, AiCreditStrategyOffer, AiCreditStrategyPromotion} from '@/lib/types'
import CreditOfferEditorDialog from './CreditOfferEditorDialog.vue'
import CreditPromotionEditorDialog from './CreditPromotionEditorDialog.vue'
import {Button} from '@/components/ui/button'
import {Checkbox} from '@/components/ui/checkbox'

const props = defineProps<{
  strategy: AiCreditStrategy
  saving: boolean
}>()

const emit = defineEmits<{
  save: [strategy: AiCreditStrategy]
}>()

const { t } = useI18n()
const draft = ref<AiCreditStrategy>(structuredClone(props.strategy))
const offerDialogOpen = ref(false)
const promotionDialogOpen = ref(false)
const editingOffer = ref<AiCreditStrategyOffer | null>(null)
const editingPromotion = ref<AiCreditStrategyPromotion | null>(null)

watch(() => props.strategy, (strategy) => {
  draft.value = structuredClone(strategy)
}, { deep: true })

function openOfferEditor(offer: AiCreditStrategyOffer | null) {
  editingOffer.value = offer
  offerDialogOpen.value = true
}

function openPromotionEditor(promotion: AiCreditStrategyPromotion | null) {
  editingPromotion.value = promotion
  promotionDialogOpen.value = true
}

function saveOffer(offer: AiCreditStrategyOffer) {
  const index = draft.value.offers.findIndex((candidate) => candidate.resourceId === offer.resourceId)
  if (index >= 0) {
    draft.value.offers[index] = offer
  } else {
    draft.value.offers.push(offer)
  }
  offerDialogOpen.value = false
}

function savePromotion(promotion: AiCreditStrategyPromotion) {
  const index = draft.value.promotions.findIndex((candidate) => candidate.resourceId === promotion.resourceId)
  if (index >= 0) {
    draft.value.promotions[index] = promotion
  } else {
    draft.value.promotions.push(promotion)
  }
  promotionDialogOpen.value = false
}

function removeOffer(offer: AiCreditStrategyOffer) {
  draft.value.offers = draft.value.offers.filter((candidate) => candidate.resourceId !== offer.resourceId)
}

function removePromotion(promotion: AiCreditStrategyPromotion) {
  draft.value.promotions = draft.value.promotions.filter((candidate) => candidate.resourceId !== promotion.resourceId)
}

function save() {
  emit('save', structuredClone(draft.value))
}

function formatMicros(micros: number): string {
  return (micros / 1_000_000).toFixed(6)
}

function offerTypeLabel(type: string): string {
  return t(`admin.credit.offerTypes.${type}`)
}

function conditionLabel(condition: AiCreditStrategyPromotion['condition']): string {
  const label = t(`admin.credit.promotionConditions.${condition.type}`)
  return condition.value ? `${label}: ${condition.value}` : label
}
</script>

<template>
  <div class="space-y-5">
    <label class="flex w-fit cursor-pointer items-center gap-2 text-sm font-medium">
      <Checkbox v-model="draft.enabled" />
      {{ t('admin.credit.strategyEnabled') }}
    </label>

    <section class="space-y-3 border-t border-border/60 pt-4">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 class="text-base font-semibold">{{ t('admin.credit.offers.title') }}</h3>
          <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.credit.offers.hint') }}</p>
        </div>
        <Button size="sm" variant="outline" @click="openOfferEditor(null)">
          <Plus class="size-3.5" />
          {{ t('admin.credit.offers.add') }}
        </Button>
      </div>

      <div v-if="draft.offers.length" class="mt-3 divide-y divide-border/35">
        <div
          v-for="offer in draft.offers"
          :key="offer.resourceId"
          class="flex flex-col gap-2 py-3 first:pt-0 last:pb-0 sm:flex-row sm:items-center sm:gap-3"
        >
          <Checkbox v-model="offer.enabled" :aria-label="t('admin.credit.offers.enabled')" />
          <div class="min-w-0 flex-1">
            <div class="flex flex-wrap items-center gap-2">
              <span class="text-sm font-medium">{{ offer.resourceId }}</span>
              <span class="text-xs text-muted-foreground">{{ offerTypeLabel(offer.type) }}</span>
            </div>
            <p class="mt-1 text-sm text-muted-foreground">
              {{ offer.price.amount }} {{ offer.price.currency }} ·
              {{ formatMicros(offer.baseCreditsMicros) }} Credit ·
              {{ t('admin.credit.offers.displayOrder') }} {{ offer.displayOrder }}
            </p>
          </div>
          <div class="flex items-center gap-1">
            <Button size="sm" variant="ghost" @click="openOfferEditor(offer)">
              <Pencil class="size-3.5" />
            </Button>
            <Button size="sm" variant="ghost" @click="removeOffer(offer)">
              <Trash2 class="size-3.5 text-destructive" />
            </Button>
          </div>
        </div>
      </div>
      <p v-else class="mt-3 text-sm text-muted-foreground">{{ t('admin.credit.offers.empty') }}</p>
    </section>

    <section class="space-y-3 border-t border-border/60 pt-4">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 class="text-base font-semibold">{{ t('admin.credit.promotions.title') }}</h3>
          <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.credit.promotions.hint') }}</p>
        </div>
        <Button size="sm" variant="outline" @click="openPromotionEditor(null)">
          <Plus class="size-3.5" />
          {{ t('admin.credit.promotions.add') }}
        </Button>
      </div>

      <div v-if="draft.promotions.length" class="mt-3 divide-y divide-border/35">
        <div
          v-for="promotion in draft.promotions"
          :key="promotion.resourceId"
          class="flex flex-col gap-2 py-3 first:pt-0 last:pb-0 sm:flex-row sm:items-center sm:gap-3"
        >
          <Checkbox v-model="promotion.enabled" :aria-label="t('admin.credit.promotions.enabled')" />
          <div class="min-w-0 flex-1">
            <div class="flex flex-wrap items-center gap-2">
              <span class="text-sm font-medium">{{ promotion.resourceId }}</span>
              <span class="text-xs text-muted-foreground">{{ t('admin.credit.promotions.priority') }} {{ promotion.priority }}</span>
            </div>
            <p class="mt-1 text-sm text-muted-foreground">{{ conditionLabel(promotion.condition) }}</p>
            <p class="mt-0.5 text-xs text-muted-foreground">
              +{{ formatMicros(promotion.benefit.bonusMicros) }} Credit ·
              {{ (promotion.benefit.discountBasisPoints / 100).toFixed(2) }}%
            </p>
          </div>
          <div class="flex items-center gap-1">
            <Button size="sm" variant="ghost" @click="openPromotionEditor(promotion)">
              <Pencil class="size-3.5" />
            </Button>
            <Button size="sm" variant="ghost" @click="removePromotion(promotion)">
              <Trash2 class="size-3.5 text-destructive" />
            </Button>
          </div>
        </div>
      </div>
      <p v-else class="mt-3 text-sm text-muted-foreground">{{ t('admin.credit.promotions.empty') }}</p>
    </section>

    <div class="flex justify-end">
      <Button size="sm" :disabled="saving" @click="save">
        {{ t('common.save') }}
      </Button>
    </div>

    <CreditOfferEditorDialog
      :open="offerDialogOpen"
      :offer="editingOffer"
      @close="offerDialogOpen = false"
      @save="saveOffer"
    />
    <CreditPromotionEditorDialog
      :open="promotionDialogOpen"
      :promotion="editingPromotion"
      @close="promotionDialogOpen = false"
      @save="savePromotion"
    />
  </div>
</template>
