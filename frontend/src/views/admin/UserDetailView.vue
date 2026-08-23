<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { adminApi } from "@/lib/services";
import type { UserDetailVo, UserRole, UserStatus } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import {
    ArrowLeft,
    BookOpen,
    Coins,
    KeyRound,
    Loader2,
    MessageSquare,
    Save,
    ShieldCheck,
    Star,
    Ticket,
    Wallet,
} from "lucide-vue-next";

const { t, locale } = useI18n();
const route = useRoute();
const router = useRouter();

const userId = computed(() => Number(route.params.userId));
const detail = ref<UserDetailVo | null>(null);
const loading = ref(false);
const error = ref("");
const savingEdit = ref(false);
const resettingPassword = ref(false);
const resetPasswordValue = ref("");
const editForm = reactive({
    username: "",
    email: "",
    role: "USER" as UserRole,
    status: "ACTIVE" as UserStatus,
});

async function load() {
    loading.value = true;
    error.value = "";
    try {
        detail.value = await adminApi.userDetail(userId.value);
        syncEditForm();
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

function syncEditForm() {
    const user = detail.value?.user;
    if (!user) {
        return;
    }
    editForm.username = user.username;
    editForm.email = user.email;
    editForm.role = user.role;
    editForm.status = user.status;
    resetPasswordValue.value = "";
}

async function saveEdit() {
    if (savingEdit.value || !detail.value) {
        return;
    }
    savingEdit.value = true;
    try {
        const updated = await adminApi.updateUser(userId.value, {
            username: editForm.username.trim() || undefined,
            email: editForm.email.trim() || undefined,
            role: editForm.role,
            status: editForm.status,
        });
        detail.value.user = updated;
        toast.success(t("admin.userUpdated"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    } finally {
        savingEdit.value = false;
    }
}

function resetEdit() {
    syncEditForm();
}

async function resetPassword() {
    if (resettingPassword.value || !resetPasswordValue.value.trim()) {
        return;
    }
    resettingPassword.value = true;
    try {
        await adminApi.updateUser(userId.value, { password: resetPasswordValue.value });
        resetPasswordValue.value = "";
        toast.success(t("admin.passwordReset"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    } finally {
        resettingPassword.value = false;
    }
}

const relatedEntries = [
    { key: "conversations", name: "admin.userDetail.entry.conversations", icon: MessageSquare },
    { key: "holdings", name: "admin.userDetail.entry.holdings", icon: Wallet },
    { key: "watchlist", name: "admin.userDetail.entry.watchlist", icon: Star },
    { key: "memory", name: "admin.userDetail.entry.memory", icon: BookOpen },
    { key: "preferences", name: "admin.userDetail.entry.preferences", icon: ShieldCheck },
    { key: "invitationUsages", name: "admin.userDetail.entry.invitationUsages", icon: Ticket },
    { key: "credits", name: "admin.userDetail.entry.credits", icon: Coins },
] as const;

function navigateTo(key: (typeof relatedEntries)[number]["key"]) {
    if (key === "conversations") {
        router.push({ name: "admin-user-conversations", params: { userId: userId.value } });
        return;
    }
    if (key === "invitationUsages") {
        router.push({ name: "admin-invitation-codes", query: { userId: String(userId.value) } });
        return;
    }
    if (key === "credits") {
        router.push({ name: "admin-credits", query: { userId: String(userId.value) } });
        return;
    }
    router.push({ name: `admin-user-${key}`, params: { userId: userId.value } });
}

function statusText(status: string): string {
    return t(`admin.userStatus.${status}`);
}

function statusVariant(status: string): "default" | "secondary" | "destructive" | "outline" {
    switch (status) {
        case "ACTIVE":
            return "secondary";
        case "LOCKED":
            return "outline";
        default:
            return "destructive";
    }
}

function backToUsers() {
    router.push({ name: "admin-users" });
}

function formatDate(value: string): string {
    return new Intl.DateTimeFormat(locale.value, { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
}

function formatTokens(n: number): string {
    if (n >= 1_000_000) {
        return `${(n / 1_000_000).toFixed(1)}M`;
    }
    if (n >= 1_000) {
        return `${(n / 1_000).toFixed(1)}K`;
    }
    return String(n);
}

onMounted(load);
</script>

<template>
  <div class="space-y-6">
    <div class="flex flex-wrap items-center justify-between gap-2">
      <Button variant="ghost" size="sm" @click="backToUsers">
        <ArrowLeft class="size-3.5" />
        {{ t("admin.backToUsers") }}
      </Button>
      <span v-if="detail" class="text-sm font-medium text-muted-foreground">{{ detail.user.username }}</span>
    </div>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <template v-else-if="detail">
      <!-- Profile summary -->
      <section class="flex items-start gap-3">
        <div
          class="flex size-10 shrink-0 items-center justify-center rounded-full bg-muted text-lg font-semibold text-muted-foreground"
        >
          {{ detail.user.username.charAt(0).toUpperCase() }}
        </div>
        <div class="min-w-0 flex-1">
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-lg font-semibold">{{ detail.user.username }}</span>
            <Badge variant="outline" class="text-xs">{{ t(`admin.roles.${detail.user.role}`) }}</Badge>
            <Badge :variant="statusVariant(detail.user.status)" class="text-xs">
              {{ statusText(detail.user.status) }}
            </Badge>
          </div>
          <p class="mt-1 text-sm text-muted-foreground">{{ detail.user.email || "—" }}</p>
          <p class="mt-1 text-xs text-muted-foreground/70">
            {{ t("admin.userDetail.registeredAt") }}: {{ formatDate(detail.user.createdAt) }}
          </p>
        </div>
      </section>

      <!-- Token usage -->
      <section class="grid grid-cols-2 gap-x-6 gap-y-4 sm:grid-cols-4">
        <div class="border-l-2 border-primary/40 pl-3">
          <p class="text-[10px] uppercase tracking-wide text-muted-foreground">
            {{ t("admin.userDetail.inputTokens") }}
          </p>
          <p class="mt-1 text-base font-semibold tabular-nums">{{ formatTokens(detail.tokenUsage.inputTokens) }}</p>
        </div>
        <div class="border-l-2 border-primary/40 pl-3">
          <p class="text-[10px] uppercase tracking-wide text-muted-foreground">
            {{ t("admin.userDetail.outputTokens") }}
          </p>
          <p class="mt-1 text-base font-semibold tabular-nums">{{ formatTokens(detail.tokenUsage.outputTokens) }}</p>
        </div>
        <div class="border-l-2 border-primary/40 pl-3">
          <p class="text-[10px] uppercase tracking-wide text-muted-foreground">
            {{ t("admin.userDetail.totalTokens") }}
          </p>
          <p class="mt-1 text-base font-semibold tabular-nums">{{ formatTokens(detail.tokenUsage.totalTokens) }}</p>
        </div>
        <div class="border-l-2 border-primary/40 pl-3">
          <p class="text-[10px] uppercase tracking-wide text-muted-foreground">
            {{ t("admin.userDetail.measuredTurns") }}
          </p>
          <p class="mt-1 text-base font-semibold tabular-nums">{{ detail.tokenUsage.measuredTurns }}</p>
        </div>
      </section>

      <div class="grid gap-4 xl:grid-cols-[minmax(0,1fr)_minmax(18rem,22rem)] xl:items-start">
        <!-- Basic information: inline editing, Lampray-style. -->
        <section class="space-y-4">
          <h2 class="text-base font-semibold">{{ t("admin.userBasicInfo") }}</h2>
          <div class="grid gap-4 sm:grid-cols-2">
            <div class="space-y-1.5">
              <label class="text-sm font-medium text-muted-foreground">{{ t("admin.userIdLabel") }}</label>
              <Input :model-value="String(detail.user.userId)" disabled />
            </div>
            <div class="space-y-1.5">
              <label class="text-sm font-medium">{{ t("auth.username") }}</label>
              <Input v-model="editForm.username" autocomplete="off" />
            </div>
            <div class="space-y-1.5">
              <label class="text-sm font-medium">{{ t("auth.email") }}</label>
              <Input v-model="editForm.email" type="email" autocomplete="off" />
            </div>
            <div class="space-y-1.5">
              <label class="text-sm font-medium">{{ t("admin.role") }}</label>
              <Select v-model="editForm.role">
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="USER">{{ t("admin.roleUser") }}</SelectItem>
                  <SelectItem value="ADMIN">{{ t("admin.roleAdmin") }}</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div class="space-y-1.5">
              <label class="text-sm font-medium">{{ t("admin.status") }}</label>
              <Select v-model="editForm.status">
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="ACTIVE">{{ t("admin.userStatus.ACTIVE") }}</SelectItem>
                  <SelectItem value="DISABLED">{{ t("admin.userStatus.DISABLED") }}</SelectItem>
                  <SelectItem value="LOCKED">{{ t("admin.userStatus.LOCKED") }}</SelectItem>
                  <SelectItem value="CANCELED">{{ t("admin.userStatus.CANCELED") }}</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div class="space-y-1.5">
              <label class="text-sm font-medium text-muted-foreground">{{ t("admin.userDetail.updatedAt") }}</label>
              <Input :model-value="formatDate(detail.user.updatedAt)" disabled />
            </div>
          </div>
          <div class="flex justify-end gap-2">
            <Button variant="outline" :disabled="savingEdit" @click="resetEdit">{{ t("common.cancel") }}</Button>
            <Button :disabled="savingEdit || !editForm.username.trim() || !editForm.email.trim()" @click="saveEdit">
              <Loader2 v-if="savingEdit" class="size-3.5 animate-spin" />
              <Save v-else class="size-3.5" />
              {{ t("common.save") }}
            </Button>
          </div>
        </section>

        <!-- Danger zone -->
        <section
          class="space-y-3 rounded-lg border border-destructive/30 bg-linear-to-tl from-destructive/10 from-5% to-background p-4 sm:p-5"
        >
          <h2 class="text-base font-semibold text-destructive">{{ t("admin.dangerZone") }}</h2>
          <div class="space-y-3">
            <div class="space-y-1.5">
              <label class="text-sm font-medium">{{ t("admin.newPassword") }}</label>
              <Input
                v-model="resetPasswordValue"
                type="password"
                autocomplete="new-password"
                :placeholder="t('admin.newPasswordHint')"
              />
            </div>
            <Button
              variant="outline"
              class="w-full"
              :disabled="resettingPassword || !resetPasswordValue.trim()"
              @click="resetPassword"
            >
              <Loader2 v-if="resettingPassword" class="size-3.5 animate-spin" />
              <KeyRound v-else class="size-3.5" />
              {{ t("admin.resetPassword") }}
            </Button>
          </div>
        </section>
      </div>

      <!-- Related resources -->
      <section class="space-y-3">
        <h2 class="text-base font-semibold">{{ t("admin.userDetail.relatedData") }}</h2>
        <div class="grid gap-2 sm:grid-cols-2 xl:grid-cols-3">
          <button
            v-for="entry in relatedEntries"
            :key="entry.key"
            type="button"
            class="row-hover flex items-center gap-3 rounded-md px-3 py-3 text-left"
            @click="navigateTo(entry.key)"
          >
            <component :is="entry.icon" class="size-4 text-muted-foreground" />
            <span class="text-sm font-medium">{{ t(entry.name) }}</span>
          </button>
        </div>
      </section>
    </template>
  </div>
</template>
