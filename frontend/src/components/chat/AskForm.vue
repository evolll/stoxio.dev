<script setup lang="ts">
import { computed, reactive, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Check, ChevronLeft, ChevronRight } from "lucide-vue-next";
import type { AskAnswer, AskQuestion } from "@/lib/services/advisor.service";
import { Card, CardContent } from "@/components/ui/card";
import { Button } from "@/components/ui/button";

type NormalizedInputType = "single" | "multi" | "text";

interface NormalizedQuestion extends AskQuestion {
    key: string;
    inputType: NormalizedInputType;
}

const props = defineProps<{
    askId: string;
    questions: AskQuestion[];
    answers?: AskAnswer[];
    pending?: boolean;
}>();

const emit = defineEmits<{ submit: [answers: AskAnswer[]] }>();

const { t } = useI18n();

const selectedById = reactive<Record<string, string[]>>({});
const textById = reactive<Record<string, string>>({});
const currentIndex = shallowRef(0);

const questions = computed<NormalizedQuestion[]>(() =>
    props.questions.map((question, index) => ({
        ...question,
        key: question.id || `question-${index + 1}`,
        inputType: normalizeInputType(question.inputType),
        options: question.options ?? [],
    })),
);

const answered = computed(() => (props.answers?.length ?? 0) > 0);
const questionCount = computed(() => questions.value.length);
const currentQuestion = computed(() => questions.value[currentIndex.value]);
const canGoPrevious = computed(() => currentIndex.value > 0);
const canGoNext = computed(() => currentIndex.value < questionCount.value - 1);
const canSubmit = computed(
    () => !answered.value && !props.pending && questions.value.length > 0 && questions.value.every(isComplete),
);

watch(questionCount, (count) => {
    if (currentIndex.value >= count) {
        currentIndex.value = Math.max(0, count - 1);
    }
});

function normalizeInputType(inputType: AskQuestion["inputType"]): NormalizedInputType {
    const normalized = String(inputType).toLowerCase();
    if (normalized === "multi") {
        return "multi";
    }
    if (normalized === "text") {
        return "text";
    }
    return "single";
}

function isChosen(question: NormalizedQuestion, label: string): boolean {
    const answer = answerFor(question);
    if (answer) {
        return answer.selectedLabels.includes(label);
    }
    return (selectedById[question.key] ?? []).includes(label);
}

function answerFor(question: NormalizedQuestion): AskAnswer | undefined {
    return props.answers?.find((answer) => answer.questionId === question.key);
}

function pick(question: NormalizedQuestion, label: string) {
    if (answered.value || props.pending) {
        return;
    }
    if (question.inputType === "single") {
        selectedById[question.key] = [label];
        return;
    }
    const current = selectedById[question.key] ?? [];
    selectedById[question.key] = current.includes(label)
        ? current.filter((item) => item !== label)
        : [...current, label];
}

function goPrevious() {
    if (canGoPrevious.value) {
        currentIndex.value -= 1;
    }
}

function goNext() {
    if (canGoNext.value) {
        currentIndex.value += 1;
    }
}

function goTo(index: number) {
    if (index >= 0 && index < questionCount.value) {
        currentIndex.value = index;
    }
}

function isComplete(question: NormalizedQuestion): boolean {
    const text = textById[question.key]?.trim() ?? "";
    return text.length > 0 || (selectedById[question.key]?.length ?? 0) > 0;
}

function submit() {
    if (!canSubmit.value) {
        return;
    }
    emit("submit", questions.value.map(answerOf));
}

function answerOf(question: NormalizedQuestion): AskAnswer {
    const text = textById[question.key]?.trim();
    return {
        questionId: question.key,
        selectedLabels: selectedById[question.key] ?? [],
        text: text && text.length > 0 ? text : undefined,
    };
}

function displayAnswer(question: NormalizedQuestion): string {
    const answer = answerFor(question);
    if (!answer) {
        return "";
    }
    return [...answer.selectedLabels, answer.text].filter(Boolean).join(" / ");
}

function questionStatus(question: NormalizedQuestion): string {
    if (answered.value) {
        return answerFor(question) ? "answered" : "empty";
    }
    return isComplete(question) ? "answered" : "empty";
}
</script>

<template>
  <Card class="overflow-hidden border-primary/40">
    <CardContent v-if="currentQuestion" class="space-y-4 py-3">
      <div class="flex items-center justify-between gap-2 text-sm text-muted-foreground">
        <Button size="icon" variant="ghost" class="size-8" :disabled="!canGoPrevious" @click="goPrevious">
          <ChevronLeft class="size-4" />
        </Button>

        <div class="flex min-w-0 flex-1 items-center justify-center gap-2">
          <span>{{ currentIndex + 1 }} / {{ questionCount }}</span>
          <div v-if="questionCount > 1" class="flex items-center gap-1">
            <button
              v-for="(question, index) in questions"
              :key="question.key"
              type="button"
              class="size-2 rounded-full transition-colors"
              :class="[
                index === currentIndex ? 'bg-primary' : 'bg-muted-foreground/30',
                questionStatus(question) === 'answered' && index !== currentIndex ? 'bg-primary/50' : '',
              ]"
              :aria-label="`Question ${index + 1}`"
              @click="goTo(index)"
            />
          </div>
        </div>

        <Button size="icon" variant="ghost" class="size-8" :disabled="!canGoNext" @click="goNext">
          <ChevronRight class="size-4" />
        </Button>
      </div>

      <div class="space-y-3">
        <p class="text-base font-medium leading-relaxed">
          {{ currentQuestion.question }}
        </p>

        <div v-if="currentQuestion.inputType !== 'text'" class="flex flex-col gap-2">
          <button
            v-for="(option, i) in currentQuestion.options"
            :key="`${currentQuestion.key}-${i}`"
            type="button"
            class="flex w-full items-start gap-2 rounded-lg border px-3 py-2 text-left text-sm transition-colors"
            :class="[
              isChosen(currentQuestion, option.label)
                ? 'border-primary bg-primary/10'
                : 'border-border hover:border-primary/50 hover:bg-muted/40',
              answered || pending ? 'cursor-default' : 'cursor-pointer',
            ]"
            :disabled="answered || pending"
            @click="pick(currentQuestion, option.label)"
          >
            <Check v-if="isChosen(currentQuestion, option.label)" class="mt-0.5 size-4 shrink-0 text-primary" />
            <span class="min-w-0">
              <span class="font-medium">{{ option.label }}</span>
              <span v-if="option.description" class="block text-sm text-muted-foreground">
                {{ option.description }}
              </span>
            </span>
          </button>
        </div>

        <textarea
          v-if="!answered"
          v-model="textById[currentQuestion.key]"
          rows="3"
          class="w-full resize-none rounded-lg border border-border bg-background px-3 py-2 text-base outline-none transition-colors focus:border-primary/50"
          :placeholder="currentQuestion.placeholder || t('chat.customAnswerPlaceholder')"
          :disabled="pending"
        />

        <p v-if="answered" class="rounded-lg bg-muted/50 px-3 py-2 text-sm text-foreground">
          {{ displayAnswer(currentQuestion) }}
        </p>
      </div>

      <div v-if="!answered" class="flex items-center justify-between gap-2">
        <Button v-if="canGoNext" size="sm" variant="outline" @click="goNext">
          {{ t("chat.askNext") }}
        </Button>
        <span v-else />
        <Button size="sm" :disabled="!canSubmit" @click="submit">
          {{ t("chat.askConfirm") }}
        </Button>
      </div>
    </CardContent>
  </Card>
</template>
