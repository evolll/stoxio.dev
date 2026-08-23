<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { Check, ChevronDown, Loader2 } from "lucide-vue-next";
import { userApi } from "@/lib/services";
import { useAuthStore } from "@/stores/auth";
import { usePrefsStore } from "@/stores/prefs";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import InvestmentPreferenceSettings from "@/components/settings/InvestmentPreferenceSettings.vue";

const { t } = useI18n();
const auth = useAuthStore();
const prefs = usePrefsStore();

const CURRENCY_OPTIONS = ["USD", "CNY", "HKD", "EUR", "JPY", "GBP"];

const displayCurrency = ref("USD");
const updatingCurrency = ref(false);
const newEmail = ref("");
const savingEmail = ref(false);
const oldPassword = ref("");
const newPassword = ref("");
const savingPassword = ref(false);

async function loadPreferences() {
    try {
        const p = await userApi.getPreferences();
        if (p?.currency) {
            displayCurrency.value = p.currency;
            prefs.setDisplayCurrency(p.currency);
        }
    } catch {
        /* keep default */
    }
}

async function changeCurrency(currency: string) {
    if (!currency || currency === displayCurrency.value) {
        return;
    }
    updatingCurrency.value = true;
    const previous = displayCurrency.value;
    displayCurrency.value = currency;
    try {
        const p = await userApi.updatePreferences({ currency });
        displayCurrency.value = p.currency ?? currency;
        prefs.setDisplayCurrency(p.currency ?? currency);
        toast.success(t("settings.saved"));
    } catch {
        displayCurrency.value = previous;
        toast.error(t("settings.saveFailed"));
    } finally {
        updatingCurrency.value = false;
    }
}

async function submitEmail() {
    const email = newEmail.value.trim();
    if (!email || savingEmail.value) {
        return;
    }
    savingEmail.value = true;
    try {
        await userApi.updateEmail({ email });
        newEmail.value = "";
        toast.success(t("settings.emailUpdated"));
    } catch {
        toast.error(t("settings.saveFailed"));
    } finally {
        savingEmail.value = false;
    }
}

async function submitPassword() {
    if (!oldPassword.value || !newPassword.value || savingPassword.value) {
        return;
    }
    savingPassword.value = true;
    try {
        await userApi.changePassword({ oldPassword: oldPassword.value, newPassword: newPassword.value });
        oldPassword.value = "";
        newPassword.value = "";
        toast.success(t("settings.passwordUpdated"));
    } catch {
        toast.error(t("settings.saveFailed"));
    } finally {
        savingPassword.value = false;
    }
}

onMounted(loadPreferences);
</script>

<template>
  <div class="flex h-full flex-col">
    <main class="min-h-0 flex-1 overflow-y-auto">
      <div class="mx-auto max-w-xl px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24">
        <h1 class="text-xl font-bold">{{ t("settings.title") }}</h1>
        <p class="mt-1 text-sm text-muted-foreground">{{ t("settings.subtitle") }}</p>

        <div class="mt-6 space-y-5">
          <!-- Display currency -->
          <div class="flex items-center justify-between">
            <div>
              <div class="text-sm font-medium">{{ t("settings.displayCurrency") }}</div>
              <div class="text-xs text-muted-foreground">{{ t("settings.displayCurrencyHint") }}</div>
            </div>
            <DropdownMenu>
              <DropdownMenuTrigger as-child>
                <Button variant="outline" size="sm" :disabled="updatingCurrency" class="min-w-20 justify-between">
                  <Loader2 v-if="updatingCurrency" class="size-3.5 animate-spin" />
                  <span v-else>{{ displayCurrency }}</span>
                  <ChevronDown class="size-3.5 opacity-60" />
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end">
                <DropdownMenuItem v-for="c in CURRENCY_OPTIONS" :key="c" @select="changeCurrency(c)">
                  <Check class="size-4" :class="displayCurrency === c ? 'opacity-100' : 'opacity-0'" />
                  {{ c }}
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          </div>

          <div class="pt-3">
            <InvestmentPreferenceSettings />
          </div>

          <!-- Account info -->
          <div>
            <div class="text-sm font-medium">{{ t("settings.account") }}</div>
            <div class="text-sm text-muted-foreground">{{ auth.user?.username }}</div>
          </div>

          <!-- Change email -->
          <div>
            <label class="mb-1.5 block text-sm font-medium">{{ t("settings.changeEmail") }}</label>
            <form class="flex gap-2" @submit.prevent="submitEmail">
              <Input v-model="newEmail" type="email" :placeholder="t('settings.newEmail')" class="flex-1" />
              <Button type="submit" size="sm" :disabled="savingEmail || !newEmail.trim()">
                <Loader2 v-if="savingEmail" class="size-3.5 animate-spin" />
                <span v-else>{{ t("common.save") }}</span>
              </Button>
            </form>
          </div>

          <!-- Change password -->
          <div>
            <label class="mb-1.5 block text-sm font-medium">{{ t("settings.changePassword") }}</label>
            <form class="space-y-2" @submit.prevent="submitPassword">
              <Input v-model="oldPassword" type="password" :placeholder="t('settings.oldPassword')" />
              <Input v-model="newPassword" type="password" :placeholder="t('settings.newPassword')" />
              <Button type="submit" size="sm" :disabled="savingPassword || !oldPassword || !newPassword">
                <Loader2 v-if="savingPassword" class="size-3.5 animate-spin" />
                <span v-else>{{ t("common.save") }}</span>
              </Button>
            </form>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>
