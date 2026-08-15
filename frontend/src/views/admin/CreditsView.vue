<script setup lang="ts">
import {onMounted, reactive, ref, shallowRef} from 'vue'
import {useI18n} from 'vue-i18n'
import {toast} from 'vue-sonner'
import {Coins, Loader2, Search, Save} from 'lucide-vue-next'
import {adminApi} from '@/lib/services'
import type {AdminAiCreditPolicy, AiCreditBalance, AiCreditLedgerEntry} from '@/lib/types'
import {Button} from '@/components/ui/button'
import {Input} from '@/components/ui/input'

const { t, locale } = useI18n()
const policy = reactive<AdminAiCreditPolicy>({
  accountingMode: 'DISABLED',
  purchaseEnabled: false,
  refundEnabled: false,
  manualGrantEnabled: false,
  scheduledTaskChargingEnabled: false,
  reservationExpirySeconds: 180,
  lowBalanceCredits: '0.000000',
})
const strategyJson = ref('')
const userIdInput = ref('')
const grantAmount = ref('')
const grantReason = ref('')
const userBalance = shallowRef<AiCreditBalance | null>(null)
const userLedger = ref<AiCreditLedgerEntry[]>([])
const loading = shallowRef(false)
const savingPolicy = shallowRef(false)
const savingStrategy = shallowRef(false)
const loadingUser = shallowRef(false)
const granting = shallowRef(false)

function assignPolicy(next: AdminAiCreditPolicy) {
  policy.accountingMode = next.accountingMode
  policy.purchaseEnabled = next.purchaseEnabled
  policy.refundEnabled = next.refundEnabled
  policy.manualGrantEnabled = next.manualGrantEnabled
  policy.scheduledTaskChargingEnabled = next.scheduledTaskChargingEnabled
  policy.reservationExpirySeconds = next.reservationExpirySeconds
  policy.lowBalanceCredits = next.lowBalanceCredits
}

async function load() {
  loading.value = true
  try {
    const [nextPolicy, nextStrategy] = await Promise.all([
      adminApi.creditPolicy(),
      adminApi.creditStrategy(),
    ])
    assignPolicy(nextPolicy)
    strategyJson.value = formatJson(nextStrategy.json)
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.credit.loadFailed'))
  } finally {
    loading.value = false
  }
}

function formatJson(value: string): string {
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

async function savePolicy() {
  if (savingPolicy.value) {
    return
  }
  savingPolicy.value = true
  try {
    const saved = await adminApi.updateCreditPolicy({...policy})
    assignPolicy(saved)
    toast.success(t('admin.credit.saved'))
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.credit.saveFailed'))
  } finally {
    savingPolicy.value = false
  }
}

async function saveStrategy() {
  if (savingStrategy.value) {
    return
  }
  let parsed: unknown
  try {
    parsed = JSON.parse(strategyJson.value)
  } catch {
    toast.error(t('admin.credit.invalidStrategy'))
    return
  }
  if (!parsed || typeof parsed !== 'object') {
    toast.error(t('admin.credit.invalidStrategy'))
    return
  }
  savingStrategy.value = true
  try {
    const saved = await adminApi.updateCreditStrategy(JSON.stringify(parsed))
    strategyJson.value = formatJson(saved.json)
    toast.success(t('admin.credit.strategySaved'))
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.credit.saveFailed'))
  } finally {
    savingStrategy.value = false
  }
}

function parseUserId(): number | null {
  const value = Number.parseInt(userIdInput.value.trim(), 10)
  return Number.isSafeInteger(value) && value > 0 ? value : null
}

async function inspectUser() {
  const userId = parseUserId()
  if (userId == null || loadingUser.value) {
    return
  }
  loadingUser.value = true
  try {
    const [balance, page] = await Promise.all([
      adminApi.creditUserBalance(userId),
      adminApi.creditUserLedger(userId),
    ])
    userBalance.value = balance
    userLedger.value = page.entries
  } catch (cause) {
    userBalance.value = null
    userLedger.value = []
    toast.error(cause instanceof Error ? cause.message : t('admin.credit.loadFailed'))
  } finally {
    loadingUser.value = false
  }
}

async function grant() {
  const userId = parseUserId()
  if (userId == null || !grantAmount.value.trim() || !grantReason.value.trim() || granting.value) {
    return
  }
  granting.value = true
  try {
    userBalance.value = await adminApi.grantCredit(userId, grantAmount.value.trim(), grantReason.value.trim())
    grantAmount.value = ''
    grantReason.value = ''
    await inspectUser()
    toast.success(t('admin.credit.granted'))
  } catch (cause) {
    toast.error(cause instanceof Error ? cause.message : t('admin.credit.grantFailed'))
  } finally {
    granting.value = false
  }
}

function formatDate(value: string): string {
  return new Intl.DateTimeFormat(locale.value, {dateStyle: 'medium', timeStyle: 'short'}).format(new Date(value))
}

onMounted(load)
</script>

<template>
  <div class="mx-auto max-w-6xl space-y-5">
    <header class="flex items-start gap-3">
      <div class="flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
        <Coins class="size-5" />
      </div>
      <div>
        <h1 class="text-xl font-semibold tracking-tight">{{ t('admin.credit.title') }}</h1>
        <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.credit.subtitle') }}</p>
      </div>
    </header>

    <div v-if="loading" class="flex justify-center py-10">
      <Loader2 class="size-6 animate-spin text-muted-foreground" />
    </div>

    <template v-else>
      <section class="rounded-lg border border-border/60 p-4 sm:p-5">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 class="text-base font-semibold">{{ t('admin.credit.policyTitle') }}</h2>
            <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.credit.policyHint') }}</p>
          </div>
          <Button size="sm" :disabled="savingPolicy" @click="savePolicy">
            <Loader2 v-if="savingPolicy" class="size-3.5 animate-spin" />
            <Save v-else class="size-3.5" />
            {{ t('common.save') }}
          </Button>
        </div>
        <div class="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <label class="space-y-1.5 text-sm font-medium">
            <span>{{ t('admin.credit.accountingMode') }}</span>
            <select v-model="policy.accountingMode" class="flex h-9 w-full rounded-md border border-input bg-background px-3 text-sm">
              <option value="DISABLED">DISABLED</option>
              <option value="OBSERVE">OBSERVE</option>
              <option value="ENFORCED">ENFORCED</option>
            </select>
          </label>
          <label class="space-y-1.5 text-sm font-medium">
            <span>{{ t('admin.credit.reservationExpiry') }}</span>
            <Input v-model.number="policy.reservationExpirySeconds" type="number" min="30" max="3600" step="1" />
          </label>
          <label class="space-y-1.5 text-sm font-medium">
            <span>{{ t('admin.credit.lowBalance') }}</span>
            <Input v-model="policy.lowBalanceCredits" inputmode="decimal" />
          </label>
        </div>
        <div class="mt-4 flex flex-wrap gap-x-6 gap-y-3 text-sm">
          <label class="flex items-center gap-2"><input v-model="policy.purchaseEnabled" type="checkbox" />{{ t('admin.credit.purchaseEnabled') }}</label>
          <label class="flex items-center gap-2"><input v-model="policy.refundEnabled" type="checkbox" />{{ t('admin.credit.refundEnabled') }}</label>
          <label class="flex items-center gap-2"><input v-model="policy.manualGrantEnabled" type="checkbox" />{{ t('admin.credit.manualGrantEnabled') }}</label>
          <label class="flex items-center gap-2"><input v-model="policy.scheduledTaskChargingEnabled" type="checkbox" />{{ t('admin.credit.scheduledCharging') }}</label>
        </div>
      </section>

      <section class="rounded-lg border border-border/60 p-4 sm:p-5">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 class="text-base font-semibold">{{ t('admin.credit.strategyTitle') }}</h2>
            <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.credit.strategyHint') }}</p>
          </div>
          <Button size="sm" :disabled="savingStrategy" @click="saveStrategy">
            <Loader2 v-if="savingStrategy" class="size-3.5 animate-spin" />
            <Save v-else class="size-3.5" />
            {{ t('common.save') }}
          </Button>
        </div>
        <textarea v-model="strategyJson" class="mt-4 min-h-[24rem] w-full resize-y rounded-md border border-input bg-background px-3 py-2 font-mono text-sm leading-6 outline-none focus-visible:ring-2 focus-visible:ring-ring" spellcheck="false" />
      </section>

      <section class="rounded-lg border border-border/60 p-4 sm:p-5">
        <div>
          <h2 class="text-base font-semibold">{{ t('admin.credit.userTitle') }}</h2>
          <p class="mt-1 text-sm text-muted-foreground">{{ t('admin.credit.userHint') }}</p>
        </div>
        <div class="mt-4 flex flex-wrap gap-2">
          <Input v-model="userIdInput" class="w-36" inputmode="numeric" :placeholder="t('admin.credit.userId')" />
          <Button variant="outline" :disabled="loadingUser" @click="inspectUser">
            <Loader2 v-if="loadingUser" class="size-3.5 animate-spin" />
            <Search v-else class="size-3.5" />
            {{ t('admin.credit.inspect') }}
          </Button>
        </div>
        <div v-if="userBalance" class="mt-4 grid gap-3 sm:grid-cols-3">
          <div class="rounded-md border border-border/60 p-3"><p class="text-sm text-muted-foreground">{{ t('credits.available') }}</p><p class="mt-1 font-semibold tabular-nums">{{ userBalance.availableCredits }}</p></div>
          <div class="rounded-md border border-border/60 p-3"><p class="text-sm text-muted-foreground">{{ t('credits.reserved') }}</p><p class="mt-1 font-semibold tabular-nums">{{ userBalance.reservedCredits }}</p></div>
          <div class="rounded-md border border-border/60 p-3"><p class="text-sm text-muted-foreground">{{ t('credits.refundable') }}</p><p class="mt-1 font-semibold tabular-nums">{{ userBalance.refundableCredits }}</p></div>
        </div>
        <div class="mt-5 grid gap-3 md:grid-cols-[10rem_minmax(0,1fr)_auto]">
          <Input v-model="grantAmount" inputmode="decimal" :placeholder="t('admin.credit.amount')" />
          <Input v-model="grantReason" :placeholder="t('admin.credit.reason')" />
          <Button :disabled="granting" @click="grant">
            <Loader2 v-if="granting" class="size-3.5 animate-spin" />
            {{ t('admin.credit.grant') }}
          </Button>
        </div>
        <div v-if="userLedger.length" class="mt-5 overflow-x-auto">
          <table class="w-full min-w-[38rem] text-left text-sm">
            <thead class="border-b border-border/60 text-muted-foreground"><tr><th class="px-2 py-2 font-medium">{{ t('credits.entryType') }}</th><th class="px-2 py-2 font-medium">{{ t('credits.amount') }}</th><th class="px-2 py-2 font-medium">{{ t('credits.description') }}</th><th class="px-2 py-2 font-medium">{{ t('credits.date') }}</th></tr></thead>
            <tbody><tr v-for="entry in userLedger" :key="entry.resourceId" class="border-b border-border/40 last:border-0"><td class="px-2 py-2">{{ entry.type }}</td><td class="px-2 py-2 tabular-nums">{{ entry.amountCredits }}</td><td class="px-2 py-2 text-muted-foreground">{{ entry.description }}</td><td class="whitespace-nowrap px-2 py-2 text-muted-foreground">{{ formatDate(entry.createdAt) }}</td></tr></tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
