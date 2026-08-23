import { computed, ref, shallowRef, watch } from "vue";
import { defineStore } from "pinia";
import { userEventStream } from "@/lib/services/events.service";
import { advisorApi } from "@/lib/services";
import type { ModelProfile } from "@/lib/types";

const CHANNEL_NAME = "stoxio_chat_sync";
const ACTIVE_STREAM_KEY = "stoxio_active_stream";

/**
 * Global chat state. The selected model is transient: it is restored from the latest assistant
 * message when a conversation or branch is opened, while only a completed assistant turn persists
 * the selected profile in history.
 */
export const useChatStore = defineStore("chat", () => {
    const conversationId = shallowRef<string | undefined>(undefined);
    const sending = shallowRef(false);
    const generatingIds = ref<Set<string>>(new Set());
    const contextTokens = shallowRef<number | null>(null);
    const models = ref<ModelProfile[]>([]);
    const modelResourceId = shallowRef<string | undefined>(undefined);
    const selectedModel = computed(() => models.value.find((model) => model.resourceId === modelResourceId.value));
    const modelUnavailable = computed(() => Boolean(modelResourceId.value) && !selectedModel.value);

    const pendingQuestion = shallowRef<string | null>(null);
    const pendingContext = shallowRef<string | null>(null);

    let stopHandler: (() => void) | null = null;
    let channel: BroadcastChannel | null = null;
    let unbindGenerating: (() => void) | null = null;

    function initChannel() {
        if (typeof BroadcastChannel === "undefined") {
            return;
        }
        channel = new BroadcastChannel(CHANNEL_NAME);
        channel.onmessage = (event) => {
            if (event.data.type === "sending") {
                sending.value = event.data.value;
            }
        };
    }

    function broadcast(type: string, value: unknown) {
        channel?.postMessage({ type, value });
    }

    watch(sending, (value) => {
        broadcast("sending", value);
    });

    function bindGeneratingStatus() {
        if (!unbindGenerating) {
            unbindGenerating = userEventStream.on("generating", (event) => {
                generatingIds.value = new Set(event.conversationIds);
            });
        }
        userEventStream.start();
        loadModels();
    }

    function setModels(list: ModelProfile[] | null | undefined) {
        models.value = [...(list ?? [])].sort((left, right) => left.order - right.order);
        if (!modelResourceId.value) {
            selectDefaultModel();
        }
    }

    function loadModels(force = false) {
        if (!force && models.value.length > 0) {
            return;
        }
        advisorApi
            .models()
            .then(setModels)
            .catch(() => undefined);
    }

    function defaultModelResourceId(): string | undefined {
        return models.value.find((model) => model.isDefault)?.resourceId ?? models.value[0]?.resourceId;
    }

    function selectDefaultModel() {
        modelResourceId.value = defaultModelResourceId();
    }

    function setModelResourceId(value: string | undefined) {
        modelResourceId.value = value;
    }

    function setContextTokens(tokens: number | null | undefined) {
        contextTokens.value = tokens ?? null;
    }

    function unbindGeneratingStatus() {
        unbindGenerating?.();
        unbindGenerating = null;
        userEventStream.stop();
    }

    function submit(question: string, context?: string) {
        if (sending.value) {
            return;
        }
        pendingQuestion.value = question;
        pendingContext.value = context ?? null;
    }

    function consumePending(): { question: string; context: string | null } | null {
        const question = pendingQuestion.value;
        const context = pendingContext.value;
        pendingQuestion.value = null;
        pendingContext.value = null;
        if (!question) {
            return null;
        }
        return { question, context };
    }

    function registerStopHandler(handler: () => void) {
        stopHandler = handler;
    }

    function clearStopHandler() {
        stopHandler = null;
    }

    function stop() {
        stopHandler?.();
    }

    function markActiveStream(id: string) {
        generatingIds.value = new Set(generatingIds.value).add(id);
        try {
            localStorage.setItem(ACTIVE_STREAM_KEY, id);
        } catch {
            return;
        }
    }

    function clearActiveStream() {
        try {
            localStorage.removeItem(ACTIVE_STREAM_KEY);
        } catch {
            return;
        }
    }

    function peekActiveStream(): string | null {
        try {
            return localStorage.getItem(ACTIVE_STREAM_KEY);
        } catch {
            return null;
        }
    }

    initChannel();

    return {
        conversationId,
        sending,
        generatingIds,
        contextTokens,
        models,
        modelResourceId,
        selectedModel,
        modelUnavailable,
        pendingQuestion,
        pendingContext,
        bindGeneratingStatus,
        unbindGeneratingStatus,
        setModels,
        loadModels,
        defaultModelResourceId,
        selectDefaultModel,
        setModelResourceId,
        setContextTokens,
        submit,
        consumePending,
        registerStopHandler,
        clearStopHandler,
        stop,
        markActiveStream,
        clearActiveStream,
        peekActiveStream,
    };
});
