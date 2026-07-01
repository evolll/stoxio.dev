<script setup lang="ts">
import {computed, onMounted, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Badge} from '@/components/ui/badge'
import {marketApi} from '@/lib/services'
import {formatMoney, formatNumber} from '@/lib/format'
import InstrumentProfileTimeline from '@/components/InstrumentProfileTimeline.vue'
import type {
  ByAmountFeeRule,
  AnnualRateFeeRule,
  ByHoldingDaysFeeRule,
  FixedFeeRule,
  InstrumentFeeRule,
  InstrumentFeeScheduleProfile,
  InstrumentProfile,
  InstrumentTradeConstraints,
  InstrumentTradeConstraintsProfile,
  Money,
} from '@/lib/types'

type TimelineTone = 'default' | 'positive' | 'warning' | 'danger' | 'muted'

interface AxisMarker {
  key: string
  label: string
  value: string
  caption?: string
  tone: TimelineTone
  position: number
}

interface AxisSegment {
  key: string
  label: string
  value: string
  caption: string
  tone: TimelineTone
  start: number
  end: number
}

interface FeeTableRow {
  key: string
  group: string
  name: string
  range: string
  bounds: string
  value: string
}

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

const tradeFeeRules = computed(() => feeSchedule.value?.rules.filter((rule) => tradeFeeTypes.has(rule.type)) ?? [])
const fundTransactionFeeRules = computed(() => feeSchedule.value?.rules.filter((rule) => fundTransactionFeeTypes.has(rule.type)) ?? [])
const subscriptionFeeRules = computed(() => feeSchedule.value?.rules.filter((rule) => rule.type === 'SUBSCRIPTION_FEE') ?? [])
const redemptionFeeRules = computed(() => feeSchedule.value?.rules.filter((rule) => rule.type === 'REDEMPTION_FEE') ?? [])
const operatingFeeRules = computed(() => feeSchedule.value?.rules.filter((rule) => operatingFeeTypes.has(rule.type)) ?? [])
const otherFeeRules = computed(() => {
  const rules = feeSchedule.value?.rules ?? []
  return rules.filter((rule) => !tradeFeeTypes.has(rule.type) && !fundTransactionFeeTypes.has(rule.type) && !operatingFeeTypes.has(rule.type))
})
const feeGroups = computed(() => [
  { key: 'trade', title: t('instrument.profile.tradeFees'), rules: tradeFeeRules.value },
  { key: 'fund', title: t('instrument.profile.fundTransactionFees'), rules: fundTransactionFeeRules.value },
  { key: 'operating', title: t('instrument.profile.operatingFees'), rules: operatingFeeRules.value },
  { key: 'other', title: t('instrument.profile.otherFees'), rules: otherFeeRules.value },
].filter((group) => group.rules.length > 0))
const feeRuleCount = computed(() => feeSchedule.value?.rules.length ?? 0)
const hasProfile = computed(() => tradeConstraints.value !== null || feeSchedule.value !== null)
const axisMarkers = computed(() => profileAxisMarkers(tradeConstraints.value))
const axisSegments = computed(() => profileAxisSegments())
const feeTableRows = computed(() => feeRows())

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
  if (percent === 0) {
    return '0%'
  }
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
  if (rule.kind === 'ANNUAL_RATE') {
    return rateText((rule as AnnualRateFeeRule).rate)
  }
  return rateText((rule as ByAmountFeeRule | ByHoldingDaysFeeRule).rate)
}

function feeRuleSubtitle(rule: InstrumentFeeRule): string {
  if (rule.kind === 'FIXED') {
    return t('instrument.profile.fixedFee')
  }
  if (rule.kind === 'ANNUAL_RATE') {
    return t('instrument.profile.annualRate')
  }
  if (rule.kind === 'BY_HOLDING_DAYS') {
    return holdingDaysRange(rule as ByHoldingDaysFeeRule)
  }
  return amountRange(rule as ByAmountFeeRule)
}

function feeRuleBounds(rule: InstrumentFeeRule): string {
  if (rule.kind !== 'BY_AMOUNT') {
    return t('common.none')
  }
  const amountRule = rule as ByAmountFeeRule
  const min = moneyText(amountRule.minFeeAmount)
  const max = moneyText(amountRule.maxFeeAmount)
  if (min && max) {
    return t('instrument.profile.feeBoundsRange', { min, max })
  }
  if (min) {
    return t('instrument.profile.minFeeWithValue', { value: min })
  }
  if (max) {
    return t('instrument.profile.maxFeeWithValue', { value: max })
  }
  return t('common.none')
}

function visibleMinBuyAmount(constraints: InstrumentTradeConstraints): Money | null {
  if (!('minBuyAmount' in constraints) || !constraints.minBuyAmount) {
    return null
  }
  if (constraints.kind !== 'LARGE_LIMITED') {
    return constraints.minBuyAmount
  }
  return sameMoney(constraints.minBuyAmount, constraints.maxBuyAmount) ? null : constraints.minBuyAmount
}

function sameMoney(left: Money, right: Money): boolean {
  return left.currency === right.currency && left.amount === right.amount
}

function feeRulesSummary(rules: InstrumentFeeRule[]): string {
  if (!rules.length) {
    return t('instrument.profile.noFeeRules')
  }
  return rules
    .map((rule) => feeRuleValue(rule))
    .filter((value, index, values) => values.indexOf(value) === index)
    .join(' / ')
}

function feeRangeSummary(rules: InstrumentFeeRule[]): string {
  if (!rules.length) {
    return t('instrument.profile.noFeeRules')
  }
  return uniqueTexts(rules.map((rule) => feeRuleSubtitle(rule))).join(' / ')
}

function uniqueTexts(values: string[]): string[] {
  return values.filter((value, index, allValues) => allValues.indexOf(value) === index)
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

function profileAxisMarkers(constraints: InstrumentTradeConstraints | null): AxisMarker[] {
  const markers: AxisMarker[] = []
  if (constraints != null) {
    markers.push({
      key: 'buy',
      label: t('instrument.profile.buy'),
      value: buyText(constraints),
      caption: buyRuleCaption(constraints),
      tone: buyTone(constraints),
      position: 0,
    })
  }
  if (constraints != null) {
    markers.push({
      key: 'sell',
      label: t('instrument.profile.sell'),
      value: sellText(constraints),
      caption: sellRuleCaption(constraints),
      tone: sellTone(constraints),
      position: 100,
    })
  }
  return markers
}

function profileAxisSegments(): AxisSegment[] {
  const segments: AxisSegment[] = []
  if (tradeFeeRules.value.length > 0) {
    segments.push(feeSegment('trade-fees', t('instrument.profile.tradeFees'), tradeFeeRules.value, 'default', 8, 30))
  }
  if (subscriptionFeeRules.value.length > 0) {
    segments.push(feeSegment('subscription-fees', feeTypeText('SUBSCRIPTION_FEE'), subscriptionFeeRules.value, 'warning', 12, 42))
  }
  if (operatingFeeRules.value.length > 0) {
    segments.push(feeSegment('operating-fees', t('instrument.profile.operatingFees'), operatingFeeRules.value, 'muted', 24, 80))
  }
  if (redemptionFeeRules.value.length > 0) {
    segments.push(feeSegment('redemption-fees', feeTypeText('REDEMPTION_FEE'), redemptionFeeRules.value, 'danger', 58, 94))
  }
  if (otherFeeRules.value.length > 0) {
    segments.push(feeSegment('other-fees', t('instrument.profile.otherFees'), otherFeeRules.value, 'muted', 42, 58))
  }
  return segments
}

function feeSegment(
  key: string,
  label: string,
  rules: InstrumentFeeRule[],
  tone: TimelineTone,
  start: number,
  end: number,
): AxisSegment {
  return {
    key,
    label,
    value: feeRulesSummary(rules),
    caption: feeRangeSummary(rules),
    tone,
    start,
    end,
  }
}

function feeTypeText(type: InstrumentFeeRule['type']): string {
  return t(`instrument.profile.feeType.${type}`)
}

function feeRows(): FeeTableRow[] {
  const rows: FeeTableRow[] = []
  let rowIndex = 0
  for (const group of feeGroups.value) {
    for (const rule of group.rules) {
      rows.push({
        key: `${group.key}-${rowIndex}`,
        group: group.title,
        name: feeRuleTitle(rule),
        range: feeRuleSubtitle(rule),
        bounds: feeRuleBounds(rule),
        value: feeRuleValue(rule),
      })
      rowIndex += 1
    }
  }
  return rows
}

function buyRuleCaption(constraints: InstrumentTradeConstraints): string | undefined {
  const details: string[] = []
  if (constraints.kind === 'LARGE_LIMITED') {
    details.push(t('instrument.profile.maxBuyWithValue', { value: formatMoney(constraints.maxBuyAmount) }))
  }
  const minBuyAmount = visibleMinBuyAmount(constraints)
  if (minBuyAmount != null) {
    details.push(t('instrument.profile.minBuyWithValue', { value: formatMoney(minBuyAmount) }))
  }
  if ('buyStepAmount' in constraints && constraints.buyStepAmount) {
    details.push(t('instrument.profile.buyStepWithValue', { value: formatMoney(constraints.buyStepAmount) }))
  }
  return details.length ? details.join(' / ') : undefined
}

function sellRuleCaption(constraints: InstrumentTradeConstraints): string | undefined {
  const details: string[] = []
  if ('minSellQuantity' in constraints && constraints.minSellQuantity != null) {
    details.push(t('instrument.profile.minSellWithValue', { value: formatNumber(constraints.minSellQuantity, 2) }))
  }
  if ('sellStepQuantity' in constraints && constraints.sellStepQuantity != null) {
    details.push(t('instrument.profile.sellStepWithValue', { value: formatNumber(constraints.sellStepQuantity, 2) }))
  }
  return details.length ? details.join(' / ') : undefined
}

function buyTone(constraints: InstrumentTradeConstraints): TimelineTone {
  if (constraints.kind === 'OPEN') {
    return 'positive'
  }
  if (constraints.kind === 'LARGE_LIMITED') {
    return 'warning'
  }
  if (constraints.kind === 'BUY_CLOSED' || constraints.kind === 'CLOSED') {
    return 'danger'
  }
  return 'muted'
}

function sellTone(constraints: InstrumentTradeConstraints): TimelineTone {
  if (constraints.kind === 'CLOSED') {
    return 'danger'
  }
  if ('sellStatus' in constraints) {
    if (constraints.sellStatus === 'OPEN') {
      return 'positive'
    }
    if (constraints.sellStatus === 'CLOSED') {
      return 'danger'
    }
  }
  return 'muted'
}

const tradeFeeTypes = new Set(['TOTAL', 'COMMISSION', 'STAMP_DUTY', 'TRANSFER_FEE', 'PLATFORM_FEE', 'TAX'])
const fundTransactionFeeTypes = new Set(['SUBSCRIPTION_FEE', 'REDEMPTION_FEE'])
const operatingFeeTypes = new Set(['MANAGEMENT_FEE', 'CUSTODY_FEE', 'SALES_SERVICE_FEE'])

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

    <div v-else-if="hasProfile" class="space-y-5">
      <InstrumentProfileTimeline
        v-if="axisMarkers.length || axisSegments.length"
        :markers="axisMarkers"
        :segments="axisSegments"
      />

      <div v-if="tradeConstraints" class="py-3">
        <div class="mb-3 flex items-center justify-between gap-3">
          <span class="text-sm font-medium text-foreground">{{ t('instrument.profile.trade') }}</span>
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
          <div v-if="visibleMinBuyAmount(tradeConstraints)">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.minBuy') }}</div>
            <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(visibleMinBuyAmount(tradeConstraints)) }}</div>
          </div>
          <div v-if="tradeConstraints.kind === 'LARGE_LIMITED'">
            <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ t('instrument.profile.maxBuy') }}</div>
            <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(tradeConstraints.maxBuyAmount) }}</div>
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
          <span class="text-sm font-medium text-foreground">{{ t('instrument.profile.feeSchedule') }}</span>
          <Badge variant="secondary" class="text-[10px]">{{ feeSchedule.currency }}</Badge>
        </div>
        <div v-if="feeRuleCount" class="overflow-hidden rounded-lg border border-border/60">
          <div class="hidden grid-cols-[6rem_minmax(0,1fr)_minmax(0,1fr)_minmax(0,1fr)_6rem] gap-3 border-b border-border/60 bg-muted/30 px-3 py-2 text-[10px] font-medium uppercase tracking-wider text-muted-foreground lg:grid">
            <span>{{ t('instrument.profile.feeCategory') }}</span>
            <span>{{ t('instrument.profile.feeName') }}</span>
            <span>{{ t('instrument.profile.feeRange') }}</span>
            <span>{{ t('instrument.profile.feeBounds') }}</span>
            <span class="text-right">{{ t('instrument.profile.feeValue') }}</span>
          </div>
          <div
            v-for="row in feeTableRows"
            :key="row.key"
            class="grid gap-1 border-b border-border/40 px-3 py-2 last:border-b-0 lg:grid-cols-[6rem_minmax(0,1fr)_minmax(0,1fr)_minmax(0,1fr)_6rem] lg:gap-3"
          >
            <div class="text-xs font-medium text-muted-foreground lg:text-sm lg:text-foreground">{{ row.group }}</div>
            <div class="text-sm font-medium text-foreground">{{ row.name }}</div>
            <div class="text-sm text-muted-foreground">{{ row.range }}</div>
            <div class="text-sm text-muted-foreground">{{ row.bounds }}</div>
            <div class="text-sm font-semibold tabular-nums text-foreground lg:text-right">{{ row.value }}</div>
          </div>
        </div>
        <p v-else class="text-sm text-muted-foreground">{{ t('instrument.profile.noFeeRules') }}</p>
      </div>
    </div>

    <p v-else class="text-sm text-muted-foreground">{{ t('instrument.profile.noProfile') }}</p>
  </section>
</template>
