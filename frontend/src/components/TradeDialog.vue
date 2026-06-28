<script setup lang="ts">
import {computed, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {ChevronDown, Loader2} from 'lucide-vue-next'
import {portfolioApi} from '@/lib/services'
import {formatMoney, formatNumber} from '@/lib/format'
import {usePrefsStore} from '@/stores/prefs'
import {Button} from '@/components/ui/button'
import {Input} from '@/components/ui/input'
import {Dialog, DialogContent, DialogHeader, DialogTitle,} from '@/components/ui/dialog'
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue,} from '@/components/ui/select'
import DateTimePicker from '@/components/DateTimePicker.vue'
import type {TradeView} from '@/lib/types'

const props = defineProps<{
  open: boolean
  instrumentId: string
  instrumentName?: string
  initialSide?: 'buy' | 'sell'
  currentPrice?: number
  currentCurrency?: string
  maxSellQty?: number
}>()

const emit = defineEmits<{
  'update:open': [value: boolean]
  success: [trade: TradeView]
}>()

const { t } = useI18n()
const prefs = usePrefsStore()

const CURRENCY_OPTIONS = ['USD', 'CNY', 'HKD', 'EUR', 'JPY', 'GBP']

const side = ref<'buy' | 'sell'>('buy')
const amount = ref('')
const tradedAt = ref('')
const currency = ref('')
const manualPrice = ref('')
const showAdvanced = ref(false)
const submitting = ref(false)
const priceWarning = ref('')

const effectiveCurrency = computed(() => currency.value || props.currentCurrency || prefs.displayCurrency)

const estimatedShares = computed(() => {
  const amt = Number(amount.value)
  const price = manualPrice.value ? Number(manualPrice.value) : props.currentPrice
  if (!amt || !price || price <= 0) {
      return null
  }
  return amt / price
})

watch(manualPrice, (val) => {
  if (!val || !props.currentPrice) {
    priceWarning.value = ''
    return
  }
  const manual = Number(val)
  if (!manual || manual <= 0) {
    priceWarning.value = ''
    return
  }
  const diff = Math.abs(manual - props.currentPrice) / props.currentPrice
  if (diff > 0.05) {
    priceWarning.value = t('trade.priceWarning', {
      diff: (diff * 100).toFixed(1),
      current: formatMoney(props.currentPrice, props.currentCurrency),
    })
  } else {
    priceWarning.value = ''
  }
})

async function submit() {
  const amt = Number(amount.value)
  if (!amt || amt <= 0 || submitting.value) {
      return
  }

  if (side.value === 'sell' && props.maxSellQty != null) {
    const price = manualPrice.value ? Number(manualPrice.value) : props.currentPrice
    if (price && amt / price > props.maxSellQty) {
      priceWarning.value = t('trade.exceedsPosition')
      return
    }
  }

  submitting.value = true
  priceWarning.value = ''
  try {
    const signedAmount = side.value === 'sell' ? -amt : amt
    const trade = await portfolioApi.trade(props.instrumentId, {
      amount: signedAmount,
      tradedAt: tradedAtValue(),
      currency: effectiveCurrency.value,
      manualPrice: manualPrice.value ? Number(manualPrice.value) : undefined,
    })
    resetForm()
    emit('update:open', false)
    emit('success', trade)
  } catch {
    priceWarning.value = t('trade.failed')
  } finally {
    submitting.value = false
  }
}

function resetForm() {
  amount.value = ''
  tradedAt.value = ''
  currency.value = ''
  manualPrice.value = ''
  showAdvanced.value = false
  priceWarning.value = ''
}

function tradedAtValue(): string {
  return tradedAt.value || new Date().toISOString()
}

watch(() => props.open, (open) => {
  if (open) {
    side.value = props.initialSide ?? 'buy'
  } else {
    resetForm()
  }
})
</script>

<template>
  <Dialog :open="open" @update:open="emit('update:open', $event)">
    <DialogContent class="max-w-sm">
      <DialogHeader>
        <DialogTitle>
          {{ t('trade.title', { symbol: instrumentName || instrumentId }) }}
        </DialogTitle>
      </DialogHeader>

      <div class="space-y-4">
        <!-- Buy / Sell toggle -->
        <div class="flex rounded-lg bg-muted p-1">
          <button
            class="flex-1 rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
            :class="side === 'buy' ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
            @click="side = 'buy'"
          >
            {{ t('trade.buy') }}
          </button>
          <button
            class="flex-1 rounded-md px-3 py-1.5 text-sm font-medium transition-colors"
            :class="side === 'sell' ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
            @click="side = 'sell'"
          >
            {{ t('trade.sell') }}
          </button>
        </div>

        <!-- Amount -->
        <div>
          <label class="mb-1.5 block text-sm font-medium">
            {{ t('trade.amount') }} ({{ effectiveCurrency }})
          </label>
          <Input
            v-model="amount"
            type="number"
            :placeholder="t('trade.amountPlaceholder')"
            min="0"
            step="any"
          />
        </div>

        <!-- Date & Time -->
        <div>
          <label class="mb-1.5 block text-sm font-medium">{{ t('trade.date') }}</label>
          <DateTimePicker v-model="tradedAt" :placeholder="t('trade.dateHint')" />
        </div>

        <!-- Estimated shares -->
        <div v-if="estimatedShares != null" class="rounded-lg bg-muted/50 px-3 py-2 text-sm text-muted-foreground">
          <span v-if="side === 'buy'">
            {{ t('trade.estimatedBuy', { shares: formatNumber(estimatedShares, 2) }) }}
          </span>
          <span v-else>
            {{ t('trade.estimatedSell', { shares: formatNumber(estimatedShares, 2) }) }}
          </span>
          <span v-if="currentPrice"> @ {{ formatMoney(currentPrice, currentCurrency) }}</span>
        </div>

        <!-- Advanced settings toggle -->
        <button
          class="flex items-center gap-1 text-xs text-muted-foreground hover:text-foreground transition-colors"
          @click="showAdvanced = !showAdvanced"
        >
          <ChevronDown class="size-3 transition-transform" :class="{ 'rotate-180': showAdvanced }" />
          {{ t('trade.advanced') }}
        </button>

        <!-- Advanced fields -->
        <div v-show="showAdvanced" class="space-y-3">
          <div>
            <label class="mb-1.5 block text-xs font-medium">{{ t('trade.currency') }}</label>
            <Select v-model="currency">
              <SelectTrigger class="h-9">
                <SelectValue :placeholder="effectiveCurrency" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem v-for="c in CURRENCY_OPTIONS" :key="c" :value="c">{{ c }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div>
            <label class="mb-1.5 block text-xs font-medium">{{ t('trade.manualPrice') }}</label>
            <Input v-model="manualPrice" type="number" :placeholder="t('trade.manualPricePlaceholder')" min="0" step="any" />
            <p class="mt-1 text-xs text-muted-foreground">{{ t('trade.manualPriceHint') }}</p>
          </div>
        </div>

        <!-- Warning -->
        <p v-if="priceWarning" class="text-xs text-amber-600 dark:text-amber-500">
          {{ priceWarning }}
        </p>

        <!-- Submit -->
        <Button class="w-full" :disabled="submitting || !amount || Number(amount) <= 0" @click="submit">
          <Loader2 v-if="submitting" class="size-4 animate-spin" />
          <span v-else>
            {{ side === 'buy' ? t('trade.confirmBuy') : t('trade.confirmSell') }}
          </span>
        </Button>
      </div>
    </DialogContent>
  </Dialog>
</template>
