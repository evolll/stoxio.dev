<script setup lang="ts">
import {computed, onMounted, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {ArrowDownUp, ReceiptText} from 'lucide-vue-next'
import {Badge} from '@/components/ui/badge'
import {marketApi} from '@/lib/services'
import {formatMoney, formatNumber} from '@/lib/format'
import type {
  ByAmountFeeRule,
  ByHoldingDaysFeeRule,
  FixedFeeRule,
  InstrumentFeeRule,
  InstrumentFeeScheduleProfile,
  InstrumentProfile,
  InstrumentTradeConstraints,
  InstrumentTradeConstraintsProfile,
  Money,
} from '@/lib/types'

const props = defineProps<{
  instrumentId: string
}>()

const { t } = useI18n()

const tradeProfile = ref<InstrumentProfile | null>(null)
const feeProfile = ref<InstrumentProfile | null>(null)
const loading = ref(false)
let loadToken = 0

const tradeConstraints = computed(() => {
  const payload = tradeProfile.value?.payload
  if (payload?.profileType !== 'TRADE_CONSTRAINTS') {
    return null
  }
  return (payload as InstrumentTradeConstraintsProfile).constraints
})

const feeSchedule = computed(() => {
  const payload = feeProfile.value?.payload
  if (payload?.profileType !== 'FEE_SCHEDULE') {
    return null
  }
  return (payload as InstrumentFeeScheduleProfile).schedule
})

const visibleFeeRules = computed(() => feeSchedule.value?.rules.slice(0, 4) ?? [])
const hasProfile = computed(() => tradeConstraints.value !== null || feeSchedule.value !== null)

async function load() {
  const token = ++loadToken
  loading.value = true
  const result = await marketApi.profiles(props.instrumentId).catch(() => null)
  if (token !== loadToken) {
    return
  }
  tradeProfile.value = profileOf(result?.profiles ?? [], 'TRADE_CONSTRAINTS')
  feeProfile.value = profileOf(result?.profiles ?? [], 'FEE_SCHEDULE')
  loading.value = false
}

function profileOf(profiles: InstrumentProfile[], type: InstrumentProfile['profileType']): InstrumentProfile | null {
  return profiles.find((profile) => profile.profileType === type) ?? null
}

function buyText(constraints: InstrumentTradeConstraints): string {
  if (constraints.kind === 'OPEN') {
    return t('instrument.profile.buyOpen')
  }
  if (constraints.kind === 'LARGE_LIMITED') {
    return t('instrument.profile.buyLimited', { amount: formatMoney(constraints.maxBuyAmount) })
  }
  if (constraints.kind === 'BUY_CLOSED' || constraints.kind === 'CLOSED') {
    return reasonText(constraints.reason)
  }
  return t('instrument.profile.unknown')
}

function sellText(constraints: InstrumentTradeConstraints): string {
  if (constraints.kind === 'CLOSED') {
    return t('instrument.profile.sellClosed')
  }
  if ('sellStatus' in constraints) {
    if (constraints.sellStatus === 'OPEN') {
      return t('instrument.profile.sellOpen')
    }
    if (constraints.sellStatus === 'CLOSED') {
      return t('instrument.profile.sellClosed')
    }
  }
  return t('instrument.profile.unknown')
}

function reasonText(reason?: string): string {
  if (reason === 'SUSPENDED') {
    return t('instrument.profile.suspended')
  }
  if (reason === 'PERIODIC_CLOSED') {
    return t('instrument.profile.periodicClosed')
  }
  if (reason === 'NOT_YET_OPEN') {
    return t('instrument.profile.notYetOpen')
  }
  return t('instrument.profile.buyClosed')
}

function moneyText(value?: Money): string | null {
  if (value == null) {
    return null
  }
  return formatMoney(value)
}

function numberText(value?: number): string | null {
  if (value == null) {
    return null
  }
  return formatNumber(value, 0)
}

function rateText(rate: number): string {
  const percent = rate * 100
  const digits = Math.abs(percent) < 0.01 ? 4 : 2
  return `${formatNumber(percent, digits)}%`
}

function feeRuleTitle(rule: InstrumentFeeRule): string {
  return t(`instrument.profile.feeType.${rule.type}`)
}

function tradeKindText(kind: InstrumentTradeConstraints['kind']): string {
  return t(`instrument.profile.kind.${kind}`)
}

function feeRuleValue(rule: InstrumentFeeRule): string {
  if (rule.kind === 'FIXED') {
    return formatMoney((rule as FixedFeeRule).fixedAmount)
  }
  return rateText((rule as ByAmountFeeRule | ByHoldingDaysFeeRule).rate)
}

function feeRuleSubtitle(rule: InstrumentFeeRule): string {
  if (rule.kind === 'FIXED') {
    return t('instrument.profile.fixedFee')
  }
  if (rule.kind === 'BY_HOLDING_DAYS') {
    return holdingDaysRange(rule as ByHoldingDaysFeeRule)
  }
  return amountRange(rule as ByAmountFeeRule)
}

function amountRange(rule: ByAmountFeeRule): string {
  const min = moneyText(rule.minApplicableAmount)
  const max = moneyText(rule.maxApplicableAmount)
  if (min && max) {
    return t('instrument.profile.amountRange', { min, max })
  }
  if (min) {
    return t('instrument.profile.amountAtLeast', { min })
  }
  if (max) {
    return t('instrument.profile.amountBelow', { max })
  }
  return t('instrument.profile.byAmount')
}

function holdingDaysRange(rule: ByHoldingDaysFeeRule): string {
  const min = numberText(rule.minHoldingDays)
  const max = numberText(rule.maxHoldingDays)
  if (min && max) {
    return t('instrument.profile.daysRange', { min, max })
  }
  if (min) {
    return t('instrument.profile.daysAtLeast', { min })
  }
  if (max) {
    return t('instrument.profile.daysBelow', { max })
  }
  return t('instrument.profile.byHoldingDays')
}

watch(() => props.instrumentId, load)
onMounted(load)
</script>

<template>
  <section>
    <div class="mb-2 flex items-center justify-between gap-3">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ t('instrument.profile.title') }}
      </span>
      <span v-if="tradeProfile || feeProfile" class="text-[11px] tabular-nums text-muted-foreground">
        {{ tradeProfile?.effectiveDate ?? feeProfile?.effectiveDate }}
      </span>
    </div>

    <div v-if="loading && !hasProfile" class="space-y-2">
      <div class="skeleton h-12 rounded-lg" />
      <div class="skeleton h-12 rounded-lg" />
    </div>

    <div v-else-if="hasProfile" class="divide-y divide-border/60 border-y border-border/60">
      <div v-if="tradeConstraints" class="py-3">
        <div class="mb-3 flex items-center justify-between gap-3">
          <div class="flex min-w-0 items-center gap-2">
            <ArrowDownUp class="size-4 text-muted-foreground" />
            <span class="text-sm font-semibold text-foreground">{{ t('instrument.profile.trade') }}</span>
          </div>
          <Badge variant="secondary" class="text-[10px]">{{ tradeKindText(tradeConstraints.kind) }}</Badge>
        </div>
        <div class="grid grid-cols-2 gap-3">
          <div>
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.buy') }}</div>
            <div class="mt-0.5 text-sm font-semibold text-foreground">{{ buyText(tradeConstraints) }}</div>
          </div>
          <div>
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.sell') }}</div>
            <div class="mt-0.5 text-sm font-semibold text-foreground">{{ sellText(tradeConstraints) }}</div>
          </div>
          <div v-if="'minBuyAmount' in tradeConstraints && tradeConstraints.minBuyAmount">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.minBuy') }}</div>
            <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(tradeConstraints.minBuyAmount) }}</div>
          </div>
          <div v-if="'buyStepAmount' in tradeConstraints && tradeConstraints.buyStepAmount">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.buyStep') }}</div>
            <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(tradeConstraints.buyStepAmount) }}</div>
          </div>
          <div v-if="'minSellQuantity' in tradeConstraints && tradeConstraints.minSellQuantity != null">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.minSell') }}</div>
            <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ formatNumber(tradeConstraints.minSellQuantity, 2) }}</div>
          </div>
          <div v-if="'sellStepQuantity' in tradeConstraints && tradeConstraints.sellStepQuantity != null">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.sellStep') }}</div>
            <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ formatNumber(tradeConstraints.sellStepQuantity, 2) }}</div>
          </div>
        </div>
      </div>

      <div v-if="feeSchedule" class="py-3">
        <div class="mb-3 flex items-center justify-between gap-3">
          <div class="flex min-w-0 items-center gap-2">
            <ReceiptText class="size-4 text-muted-foreground" />
            <span class="text-sm font-semibold text-foreground">{{ t('instrument.profile.feeSchedule') }}</span>
          </div>
          <Badge variant="secondary" class="text-[10px]">{{ feeSchedule.currency }}</Badge>
        </div>
        <div v-if="visibleFeeRules.length" class="divide-y divide-border/60">
          <div v-for="rule in visibleFeeRules" :key="`${rule.kind}-${rule.type}-${feeRuleSubtitle(rule)}`" class="flex items-baseline justify-between gap-3 py-2 first:pt-0 last:pb-0">
            <div class="min-w-0">
              <div class="truncate text-sm font-medium text-foreground">{{ feeRuleTitle(rule) }}</div>
              <div class="text-xs text-muted-foreground">{{ feeRuleSubtitle(rule) }}</div>
            </div>
            <div class="shrink-0 text-sm font-semibold tabular-nums text-foreground">{{ feeRuleValue(rule) }}</div>
          </div>
        </div>
        <p v-else class="text-sm text-muted-foreground">{{ t('instrument.profile.noFeeRules') }}</p>
      </div>
    </div>

    <p v-else class="text-sm text-muted-foreground">{{ t('instrument.profile.noProfile') }}</p>
  </section>
</template>
