<script setup lang="ts">
// Create form for a scheduled task. The kind selector switches the trigger/action shape:
//   - reminder   : CRON trigger + STATIC_NOTIFY (a fixed message)
//   - agent      : CRON trigger + AGENT_RUN (an instruction the agent runs each time)
//   - price alert: EVENT (price-cross) trigger + STATIC_NOTIFY
// Builds a ScheduledTaskRequest and emits it; the parent calls the API.
import { computed, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import type { ScheduledTaskRequest, TaskComparator, TaskEventMetric } from "@/lib/types";

const emit = defineEmits<{
    submit: [request: ScheduledTaskRequest];
    cancel: [];
}>();

const { t } = useI18n();

type Kind = "reminder" | "agent" | "alert" | "portfolioAlert";

const kind = shallowRef<Kind>("reminder");
const title = shallowRef("");
const cron = shallowRef("0 0 9 * * *");
const message = shallowRef("");
const instruction = shallowRef("");
const instrumentId = shallowRef("");
const direction = shallowRef<TaskComparator>("GTE");
const threshold = shallowRef<string | number>("");
const riskMetric = shallowRef<TaskEventMetric>("PORTFOLIO_CONCENTRATION_PERCENT");
const emailDelivery = shallowRef(false);

const numericThreshold = computed(() => {
    return typeof threshold.value === "number" ? threshold.value : null;
});

const valid = computed(() => {
    if (!title.value.trim()) {
        return false;
    }
    if (kind.value === "reminder") {
        return !!cron.value.trim() && !!message.value.trim();
    }
    if (kind.value === "agent") {
        return !!cron.value.trim() && !!instruction.value.trim();
    }
    if (kind.value === "alert") {
        return !!instrumentId.value.trim() && numericThreshold.value != null && !!message.value.trim();
    }
    return numericThreshold.value != null && !!message.value.trim();
});

function build(): ScheduledTaskRequest {
    if (kind.value === "agent") {
        return {
            title: title.value.trim(),
            trigger: { type: "CRON", cron: cron.value.trim() },
            action: { type: "AGENT_RUN", instruction: instruction.value.trim() },
            channels: emailDelivery.value ? ["EMAIL"] : undefined,
        };
    }
    if (kind.value === "alert") {
        const alertThreshold = numericThreshold.value;
        if (alertThreshold == null) {
            throw new Error("Missing alert threshold");
        }
        return {
            title: title.value.trim(),
            trigger: {
                type: "EVENT",
                eventType: "QUOTE_UPDATED",
                instrumentId: instrumentId.value.trim(),
                comparator: direction.value,
                threshold: alertThreshold,
            },
            action: {
                type: "STATIC_NOTIFY",
                title: title.value.trim(),
                body: message.value.trim(),
                link: instrumentId.value.trim(),
            },
            channels: emailDelivery.value ? ["EMAIL"] : undefined,
        };
    }
    if (kind.value === "portfolioAlert") {
        const alertThreshold = numericThreshold.value;
        if (alertThreshold == null) {
            throw new Error("Missing alert threshold");
        }
        return {
            title: title.value.trim(),
            trigger: {
                type: "EVENT",
                eventType: "PORTFOLIO_RISK_UPDATED",
                eventCondition: {
                    metric: riskMetric.value,
                    comparator: direction.value,
                    threshold: alertThreshold,
                },
            },
            action: {
                type: "STATIC_NOTIFY",
                title: title.value.trim(),
                body: message.value.trim(),
            },
            channels: emailDelivery.value ? ["EMAIL"] : undefined,
        };
    }
    return {
        title: title.value.trim(),
        trigger: { type: "CRON", cron: cron.value.trim() },
        action: { type: "STATIC_NOTIFY", title: title.value.trim(), body: message.value.trim() },
        channels: emailDelivery.value ? ["EMAIL"] : undefined,
    };
}

function submit() {
    if (!valid.value) {
        return;
    }
    emit("submit", build());
}
</script>

<template>
  <div class="mx-auto w-full max-w-2xl">
    <h1 class="text-xl font-semibold text-foreground">{{ t("schedule.newTask") }}</h1>

    <!-- Kind selector. -->
    <div class="mt-5 flex gap-2">
      <button
        v-for="k in ['reminder', 'agent', 'alert', 'portfolioAlert'] as const"
        :key="k"
        type="button"
        class="rounded-lg border px-3 py-1.5 text-xs font-medium transition-colors"
        :class="
          kind === k
            ? 'border-primary bg-primary/10 text-primary'
            : 'border-border/60 text-muted-foreground hover:bg-accent'
        "
        @click="kind = k"
      >
        {{ t(`schedule.kindOption${k.charAt(0).toUpperCase() + k.slice(1)}`) }}
      </button>
    </div>

    <div class="mt-5 space-y-4">
      <div>
        <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldTitle") }}</label>
        <Input v-model="title" class="mt-1" :placeholder="t('schedule.fieldTitlePlaceholder')" />
      </div>

      <!-- CRON-based kinds. -->
      <div v-if="kind !== 'alert' && kind !== 'portfolioAlert'">
        <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldCron") }}</label>
        <Input v-model="cron" class="mt-1 font-mono" placeholder="0 0 9 * * *" />
      </div>

      <!-- Price-alert fields. -->
      <template v-if="kind === 'alert' || kind === 'portfolioAlert'">
        <div v-if="kind === 'alert'">
          <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldInstrument") }}</label>
          <Input v-model="instrumentId" class="mt-1 font-mono" placeholder="STOCK.CN.600519" />
        </div>
        <div v-else>
          <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldRiskMetric") }}</label>
          <Select v-model="riskMetric">
            <SelectTrigger class="mt-1">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="PORTFOLIO_CONCENTRATION_PERCENT">{{ t("schedule.riskConcentration") }}</SelectItem>
              <SelectItem value="PORTFOLIO_MAX_DRAWDOWN_PERCENT">{{ t("schedule.riskMaxDrawdown") }}</SelectItem>
              <SelectItem value="PORTFOLIO_ANNUALIZED_VOLATILITY_PERCENT">{{
                t("schedule.riskVolatility")
              }}</SelectItem>
            </SelectContent>
          </Select>
        </div>
        <div class="flex gap-3">
          <div class="flex-1">
            <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldDirection") }}</label>
            <Select v-model="direction">
              <SelectTrigger class="mt-1">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="GTE">{{ t("schedule.dirAbove") }}</SelectItem>
                <SelectItem value="LTE">{{ t("schedule.dirBelow") }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div class="flex-1">
            <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldThreshold") }}</label>
            <Input v-model.number="threshold" type="number" class="mt-1" placeholder="1800" />
          </div>
        </div>
      </template>

      <!-- Agent instruction vs static message. -->
      <div v-if="kind === 'agent'">
        <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldInstruction") }}</label>
        <textarea
          v-model="instruction"
          rows="3"
          class="mt-1 w-full resize-none rounded-lg border border-border/60 bg-background px-3 py-2 text-sm text-foreground outline-none focus:ring-1 focus:ring-primary/20"
          :placeholder="t('schedule.fieldInstructionPlaceholder')"
        />
      </div>
      <div v-else>
        <label class="text-[11px] text-muted-foreground">{{ t("schedule.fieldMessage") }}</label>
        <textarea
          v-model="message"
          rows="2"
          class="mt-1 w-full resize-none rounded-lg border border-border/60 bg-background px-3 py-2 text-sm text-foreground outline-none focus:ring-1 focus:ring-primary/20"
          :placeholder="t('schedule.fieldMessagePlaceholder')"
        />
      </div>

      <div class="flex items-start gap-3">
        <Checkbox id="task-email-delivery" v-model="emailDelivery" class="mt-0.5" />
        <div>
          <label for="task-email-delivery" class="text-sm font-medium text-foreground">
            {{ t("schedule.deliveryEmail") }}
          </label>
          <p class="mt-0.5 text-xs text-muted-foreground">{{ t("schedule.deliveryEmailHint") }}</p>
        </div>
      </div>
    </div>

    <div class="mt-6 flex items-center gap-2">
      <button
        class="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-opacity hover:opacity-90 disabled:opacity-40"
        :disabled="!valid"
        @click="submit"
      >
        {{ t("schedule.create") }}
      </button>
      <button
        class="hover-surface rounded-lg border border-border/60 px-4 py-2 text-sm font-medium text-muted-foreground transition-colors"
        @click="emit('cancel')"
      >
        {{ t("common.cancel") }}
      </button>
    </div>
  </div>
</template>
