<script setup lang="ts">
// Login + register. On success stores JWT in the auth store and redirects.
import { computed, nextTick, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRoute, useRouter } from "vue-router";
import { AlertCircle, Check, Loader2, MailCheck, X } from "lucide-vue-next";
import { useAuthStore } from "@/stores/auth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import PasswordInput from "@/components/auth/PasswordInput.vue";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { ApiError } from "@/lib/api";
import { authApi, legalApi } from "@/lib/services";
import type { LegalDocumentVo, RegisterPolicy } from "@/lib/types";
import { Checkbox } from "@/components/ui/checkbox";

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();
const { t, locale } = useI18n();

const mode = ref<"login" | "register">("login");
const status = ref<"idle" | "loading" | "success" | "error">("idle");
const errorMsg = ref("");
const fieldErrors = ref<Record<string, string>>({});

const loginForm = ref({ username: "", password: "" });
const registerForm = ref({
    username: "",
    email: "",
    password: "",
    passwordConfirmation: "",
    invitationCode: "",
});
const acceptedLegalDocuments = ref<string[]>([]);
const requiredLegalDocuments = ref<LegalDocumentVo[]>([]);

// Registration policy from the server, decides whether the register tab and the invitation field
// show. Defaults keep the register entry visible until the real policy lands.
const policy = ref<RegisterPolicy>({
    registrationEnabled: true,
    invitationRequired: false,
    emailVerificationRequired: true,
});
// Set after a successful signup so the form is replaced by a "check your email" notice.
const registered = ref(false);
const resendStatus = ref<"idle" | "loading" | "sent">("idle");

onMounted(async () => {
    try {
        const [registerPolicy, legalDocuments] = await Promise.all([
            authApi.getRegisterPolicy(),
            legalApi.documents(locale.value),
        ]);
        policy.value = registerPolicy;
        requiredLegalDocuments.value = legalDocuments.filter((document) => document.requiredForRegistration);
    } catch {
        // Keep the permissive defaults when the policy cannot be fetched.
    }
});

const loginButtonText = computed(() => {
    switch (status.value) {
        case "loading":
            return t("auth.loggingIn");
        case "success":
            return t("auth.loginSuccess");
        case "error":
            return errorMsg.value;
        default:
            return t("auth.login");
    }
});

const registerButtonText = computed(() => {
    switch (status.value) {
        case "loading":
            return t("auth.registering");
        case "success":
            return t("auth.registerSuccess");
        case "error":
            return errorMsg.value;
        default:
            return t("auth.createAccount");
    }
});

const invitationLabel = computed(() =>
    policy.value.invitationRequired ? t("auth.invitationCode") : t("auth.invitationCodeOptional"),
);

function clearFieldError(field: string) {
    delete fieldErrors.value[field];
}

async function redirectAfterAuth() {
    const target = route.query.redirect as string | undefined;
    try {
        if (target) {
            await router.push(target);
        } else {
            await router.push({ name: "agent" });
        }
    } catch {
        window.location.href = target || "/";
    }
}

async function submitLogin() {
    fieldErrors.value = {};
    errorMsg.value = "";
    status.value = "loading";
    try {
        await auth.login({ ...loginForm.value });
        status.value = "success";
        await nextTick();
        await redirectAfterAuth();
    } catch {
        errorMsg.value = t("auth.usernameOrPasswordError");
        fieldErrors.value = {
            username: t("auth.usernameOrPasswordError"),
            password: t("auth.usernameOrPasswordError"),
        };
        status.value = "error";
        setTimeout(() => {
            status.value = "idle";
        }, 2000);
    }
}

async function submitRegister() {
    fieldErrors.value = {};
    errorMsg.value = "";
    if (!validatePasswordConfirmation()) {
        status.value = "error";
        setTimeout(() => {
            status.value = "idle";
        }, 2000);
        return;
    }
    const invitationCode = registerForm.value.invitationCode.trim();
    const acceptedDocuments = new Set(acceptedLegalDocuments.value);
    if (requiredLegalDocuments.value.some((document) => !acceptedDocuments.has(document.key))) {
        errorMsg.value = t("auth.legalConsentRequired");
        fieldErrors.value = { legal: errorMsg.value };
        status.value = "error";
        setTimeout(() => {
            status.value = "idle";
        }, 2000);
        return;
    }
    status.value = "loading";
    try {
        // The account is created disabled and must be activated via the email link, so we do not log in
        // automatically; instead we show the "check your email" notice.
        await auth.register({
            username: registerForm.value.username,
            email: registerForm.value.email,
            password: registerForm.value.password,
            invitationCode: invitationCode || undefined,
            acceptedLegalDocuments: [...acceptedDocuments],
            language: locale.value,
        });
        status.value = "idle";
        registered.value = true;
    } catch (e) {
        errorMsg.value = e instanceof ApiError ? e.message : t("auth.registerFailed");
        // Map specific API errors to fields when possible
        if (e instanceof ApiError) {
            const lower = e.message.toLowerCase();
            if (lower.includes("username")) {
                fieldErrors.value.username = e.message;
            } else if (lower.includes("email")) {
                fieldErrors.value.email = e.message;
            } else if (lower.includes("password")) {
                fieldErrors.value.password = e.message;
            } else if (lower.includes("invitation")) {
                fieldErrors.value.invitationCode = e.message;
            }
        }
        if (Object.keys(fieldErrors.value).length === 0) {
            fieldErrors.value = { username: errorMsg.value };
        }
        status.value = "error";
        setTimeout(() => {
            status.value = "idle";
        }, 2000);
    }
}

function validatePasswordConfirmation(): boolean {
    if (!registerForm.value.passwordConfirmation) {
        errorMsg.value = t("auth.fieldRequired");
        fieldErrors.value = { passwordConfirmation: errorMsg.value };
        return false;
    }
    if (registerForm.value.password !== registerForm.value.passwordConfirmation) {
        errorMsg.value = t("auth.passwordConfirmationMismatch");
        fieldErrors.value = { passwordConfirmation: errorMsg.value };
        return false;
    }
    return true;
}

function clearPasswordErrors() {
    clearFieldError("password");
    clearFieldError("passwordConfirmation");
}

const allLegalAccepted = computed(
    () =>
        requiredLegalDocuments.value.length > 0 &&
        requiredLegalDocuments.value.every((document) => acceptedLegalDocuments.value.includes(document.key)),
);

function toggleAllLegalDocuments(checked: boolean | "indeterminate") {
    acceptedLegalDocuments.value = checked === true ? requiredLegalDocuments.value.map((document) => document.key) : [];
    clearFieldError("legal");
}

async function resendVerification() {
    if (resendStatus.value !== "idle") {
        return;
    }
    resendStatus.value = "loading";
    try {
        await authApi.resendVerification({ email: registerForm.value.email });
        resendStatus.value = "sent";
    } catch {
        resendStatus.value = "idle";
    }
}

function backToLogin() {
    registered.value = false;
    resendStatus.value = "idle";
    mode.value = "login";
}
</script>

<template>
  <div class="flex min-h-dvh items-center justify-center bg-background px-4">
    <div class="w-full max-w-sm">
      <div class="mb-8 flex flex-col items-center gap-2">
        <img src="/logo-icon.svg" alt="Stoxio" class="size-12" />
        <h1 class="text-2xl font-semibold tracking-tight">{{ t("app.name") }}</h1>
        <p class="text-sm text-muted-foreground">{{ t("app.tagline") }}</p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>{{ t("auth.welcome") }}</CardTitle>
          <CardDescription>{{ t("auth.subtitle") }}</CardDescription>
        </CardHeader>
        <CardContent>
          <Tabs v-model="mode">
            <TabsList class="grid w-full" :class="policy.registrationEnabled ? 'grid-cols-2' : 'grid-cols-1'">
              <TabsTrigger value="login">{{ t("auth.login") }}</TabsTrigger>
              <TabsTrigger v-if="policy.registrationEnabled" value="register">{{ t("auth.register") }}</TabsTrigger>
            </TabsList>

            <TabsContent value="login">
              <form class="mt-2 space-y-3" @submit.prevent="submitLogin">
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="login-user">{{ t("auth.username") }}</label>
                  <Input
                    id="login-user"
                    v-model="loginForm.username"
                    :placeholder="t('auth.usernamePlaceholder')"
                    autocomplete="username"
                    :aria-invalid="!!fieldErrors.username"
                    @focus="clearFieldError('username')"
                  />
                  <p v-if="fieldErrors.username" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.username }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="login-pass">{{ t("auth.password") }}</label>
                  <PasswordInput
                    id="login-pass"
                    v-model="loginForm.password"
                    :placeholder="t('auth.passwordPlaceholder')"
                    autocomplete="current-password"
                    :aria-invalid="!!fieldErrors.password"
                    @focus="clearFieldError('password')"
                  />
                  <p v-if="fieldErrors.password" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.password }}
                  </p>
                </div>
                <Button
                  type="submit"
                  class="w-full"
                  :disabled="status !== 'idle'"
                  :class="{
                    'bg-green-600 hover:bg-green-600': status === 'success',
                    'bg-destructive hover:bg-destructive': status === 'error',
                  }"
                >
                  <Loader2 v-if="status === 'loading'" class="size-4 animate-spin" />
                  <Check v-else-if="status === 'success'" class="size-4" />
                  <X v-else-if="status === 'error'" class="size-4" />
                  {{ loginButtonText }}
                </Button>
              </form>
            </TabsContent>

            <TabsContent value="register">
              <div v-if="registered" class="mt-2 flex flex-col items-center gap-3 py-4 text-center">
                <div class="flex size-12 items-center justify-center rounded-full bg-primary/10 text-primary">
                  <MailCheck class="size-6" />
                </div>
                <p class="text-base font-medium">{{ t("auth.verificationSent") }}</p>
                <p class="text-sm text-muted-foreground">
                  {{ t("auth.verificationSentHint", { email: registerForm.email }) }}
                </p>
                <div class="flex items-center gap-2">
                  <Button variant="outline" size="sm" :disabled="resendStatus !== 'idle'" @click="resendVerification">
                    <Loader2 v-if="resendStatus === 'loading'" class="size-4 animate-spin" />
                    {{ resendStatus === "sent" ? t("auth.verificationResent") : t("auth.resendVerification") }}
                  </Button>
                  <Button variant="ghost" size="sm" @click="backToLogin">{{ t("auth.backToLogin") }}</Button>
                </div>
              </div>
              <form v-else class="mt-2 space-y-3" @submit.prevent="submitRegister">
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-user">{{ t("auth.username") }}</label>
                  <Input
                    id="reg-user"
                    v-model="registerForm.username"
                    :placeholder="t('auth.usernamePlaceholder')"
                    autocomplete="username"
                    :aria-invalid="!!fieldErrors.username"
                    @focus="clearFieldError('username')"
                  />
                  <p v-if="fieldErrors.username" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.username }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-email">{{ t("auth.email") }}</label>
                  <Input
                    id="reg-email"
                    v-model="registerForm.email"
                    type="email"
                    :placeholder="t('auth.emailPlaceholder')"
                    autocomplete="email"
                    :aria-invalid="!!fieldErrors.email"
                    @focus="clearFieldError('email')"
                  />
                  <p v-if="fieldErrors.email" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.email }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-pass">{{ t("auth.password") }}</label>
                  <PasswordInput
                    id="reg-pass"
                    v-model="registerForm.password"
                    :placeholder="t('auth.passwordPlaceholder')"
                    autocomplete="new-password"
                    :aria-invalid="!!fieldErrors.password"
                    @update:model-value="clearPasswordErrors"
                    @focus="clearPasswordErrors"
                  />
                  <p v-if="fieldErrors.password" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.password }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-pass-confirmation">{{ t("auth.confirmPassword") }}</label>
                  <PasswordInput
                    id="reg-pass-confirmation"
                    v-model="registerForm.passwordConfirmation"
                    :placeholder="t('auth.confirmPasswordPlaceholder')"
                    autocomplete="new-password"
                    :aria-invalid="!!fieldErrors.passwordConfirmation"
                    @update:model-value="clearPasswordErrors"
                    @focus="clearPasswordErrors"
                  />
                  <p v-if="fieldErrors.passwordConfirmation" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.passwordConfirmation }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-invite">{{ invitationLabel }}</label>
                  <Input
                    id="reg-invite"
                    v-model="registerForm.invitationCode"
                    :placeholder="t('auth.invitationCodePlaceholder')"
                    :required="policy.invitationRequired"
                    :aria-required="policy.invitationRequired"
                    :aria-invalid="!!fieldErrors.invitationCode"
                    autocomplete="off"
                    @focus="clearFieldError('invitationCode')"
                  />
                  <p v-if="fieldErrors.invitationCode" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.invitationCode }}
                  </p>
                </div>
                <div v-if="requiredLegalDocuments.length > 0" class="space-y-2">
                  <label class="flex cursor-pointer items-start gap-2.5 text-sm leading-5">
                    <Checkbox
                      class="mt-0.5"
                      :model-value="allLegalAccepted"
                      @update:model-value="toggleAllLegalDocuments"
                    />
                    <span>
                      {{ t("auth.legalConsentPrefix") }}
                      <template v-for="(document, index) in requiredLegalDocuments" :key="document.key">
                        <RouterLink
                          :to="{ name: 'legal-document', params: { documentKey: document.key } }"
                          target="_blank"
                          class="font-medium text-primary hover:underline"
                        >
                          {{ t("auth.legalTitleQuoted", { title: document.title }) }}
                        </RouterLink>
                        <span v-if="index < requiredLegalDocuments.length - 2">{{ t("auth.legalListSeparator") }}</span>
                        <span v-else-if="index === requiredLegalDocuments.length - 2">{{ t("auth.legalAnd") }}</span>
                      </template>
                    </span>
                  </label>
                  <p v-if="fieldErrors.legal" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.legal }}
                  </p>
                </div>
                <Button
                  type="submit"
                  class="w-full"
                  :disabled="status !== 'idle'"
                  :class="{
                    'bg-green-600 hover:bg-green-600': status === 'success',
                    'bg-destructive hover:bg-destructive': status === 'error',
                  }"
                >
                  <Loader2 v-if="status === 'loading'" class="size-4 animate-spin" />
                  <Check v-else-if="status === 'success'" class="size-4" />
                  <X v-else-if="status === 'error'" class="size-4" />
                  {{ registerButtonText }}
                </Button>
              </form>
            </TabsContent>
          </Tabs>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
