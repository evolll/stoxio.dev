<script setup lang="ts">
// Admin invitation code management: batch-generate codes, list them, toggle/delete, and trace the
// users each code registered.
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { ArrowLeft, ChevronLeft, ChevronRight, Loader2, Ticket, Trash2, Users, X } from "lucide-vue-next";
import { invitationApi } from "@/lib/services";
import type { InvitationCodeUsageVo, InvitationCodeVo } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const PAGE_SIZE = 25;

const userIdFilter = computed(() => {
    const raw = route.query.userId;
    const parsed = typeof raw === "string" ? Number(raw) : Number.NaN;
    return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : null;
});

const codes = ref<InvitationCodeVo[]>([]);
const userUsages = ref<InvitationCodeUsageVo[]>([]);
const loading = ref(false);
const error = ref("");
const page = ref(0);
const total = ref(0);
const totalPages = ref(0);

const form = ref({ count: 10, maxUses: 1, expiresInDays: 0, note: "" });
const generating = ref(false);

// Usage trace dialog state.
const usagesOpen = ref(false);
const usagesLoading = ref(false);
const usages = ref<InvitationCodeUsageVo[]>([]);
const activeCode = ref<InvitationCodeVo | null>(null);
const usagePage = ref(0);
const usageTotal = ref(0);
const usageTotalPages = ref(0);

async function load() {
    loading.value = true;
    error.value = "";
    try {
        if (userIdFilter.value != null) {
            const result = await invitationApi.usagesByUser(userIdFilter.value, page.value, PAGE_SIZE);
            userUsages.value = result?.content ?? [];
            codes.value = [];
            total.value = result?.total ?? 0;
            totalPages.value = result?.totalPages ?? Math.ceil((result?.total ?? 0) / PAGE_SIZE);
            return;
        }
        const result = await invitationApi.list(page.value, PAGE_SIZE);
        codes.value = result?.content ?? [];
        userUsages.value = [];
        total.value = result?.total ?? 0;
        totalPages.value = result?.totalPages ?? Math.ceil((result?.total ?? 0) / PAGE_SIZE);
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

async function generate() {
    if (generating.value) {
        return;
    }
    generating.value = true;
    try {
        // The backend expects an absolute expiry instant; translate the day offset here, and omit it for
        // a never-expiring batch.
        const expiresAt =
            form.value.expiresInDays > 0
                ? new Date(Date.now() + form.value.expiresInDays * 86400000).toISOString()
                : null;
        await invitationApi.generate({
            count: form.value.count,
            maxUses: form.value.maxUses,
            expiresAt,
            note: form.value.note || null,
        });
        toast.success(t("admin.invitation.generated"));
        page.value = 0;
        await load();
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.invitation.generateFailed"));
    } finally {
        generating.value = false;
    }
}

async function toggleEnabled(code: InvitationCodeVo) {
    try {
        const updated = await invitationApi.setEnabled(code.id, !code.enabled);
        Object.assign(code, updated);
        toast.success(t("admin.userUpdated"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    }
}

async function remove(code: InvitationCodeVo) {
    if (!window.confirm(t("admin.invitation.confirmDelete"))) {
        return;
    }
    try {
        await invitationApi.remove(code.id);
        toast.success(t("admin.invitation.deleted"));
        if (codes.value.length === 1 && page.value > 0) {
            page.value--;
        }
        await load();
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.invitation.deleteFailed"));
    }
}

async function openUsages(code: InvitationCodeVo) {
    activeCode.value = code;
    usagesOpen.value = true;
    usagePage.value = 0;
    await loadUsages(code);
}

async function loadUsages(code: InvitationCodeVo) {
    usagesLoading.value = true;
    usages.value = [];
    try {
        const result = await invitationApi.usages(code.id, usagePage.value, PAGE_SIZE);
        if (activeCode.value?.id !== code.id) {
            return;
        }
        usages.value = result?.content ?? [];
        usageTotal.value = result?.total ?? 0;
        usageTotalPages.value = result?.totalPages ?? 0;
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.loadFailed"));
    } finally {
        usagesLoading.value = false;
    }
}

function previousPage() {
    if (page.value <= 0) {
        return;
    }
    page.value--;
    load();
}

function nextPage() {
    if (page.value >= totalPages.value - 1) {
        return;
    }
    page.value++;
    load();
}

function previousUsagePage() {
    if (usagePage.value <= 0 || activeCode.value == null) {
        return;
    }
    usagePage.value--;
    loadUsages(activeCode.value);
}

function nextUsagePage() {
    if (usagePage.value >= usageTotalPages.value - 1 || activeCode.value == null) {
        return;
    }
    usagePage.value++;
    loadUsages(activeCode.value);
}

function usesText(code: InvitationCodeVo): string {
    const cap = code.maxUses < 0 ? t("admin.invitation.unlimited") : code.maxUses;
    return `${code.usedCount} / ${cap}`;
}

function expiresText(code: InvitationCodeVo): string {
    // The backend uses the epoch instant as the "never expires" sentinel.
    if (!code.expiresAt || new Date(code.expiresAt).getTime() <= 0) {
        return t("admin.invitation.neverExpires");
    }
    return new Date(code.expiresAt).toLocaleString();
}

function formatDate(dateStr: string): string {
    return new Date(dateStr).toLocaleString();
}

function backToUserDetail() {
    if (userIdFilter.value != null) {
        router.push({ name: "admin-user-detail", params: { userId: userIdFilter.value } });
    }
}

async function clearUserFilter() {
    page.value = 0;
    await router.replace({ name: "admin-invitation-codes" });
    load();
}

onMounted(load);
</script>

<template>
  <div class="space-y-5">
    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="userIdFilter != null" class="flex flex-wrap items-center gap-2 border-b border-border/60 pb-3 text-sm">
      <Button variant="ghost" size="sm" @click="backToUserDetail">
        <ArrowLeft class="size-3.5" />
        {{ t("admin.backToUserDetail") }}
      </Button>
      <span class="text-muted-foreground">{{ t("admin.invitation.userFilter", { userId: userIdFilter }) }}</span>
      <Button variant="ghost" size="sm" @click="clearUserFilter">
        <X class="size-3.5" />
        {{ t("admin.clearFilter") }}
      </Button>
    </div>

    <!-- Generate form -->
    <section v-if="userIdFilter == null" class="space-y-3 border-b border-border/60 pb-5">
      <div class="flex items-center gap-2 text-base font-medium">
        <Ticket class="size-4" />{{ t("admin.invitation.generate") }}
      </div>
      <div class="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-[6rem_6rem_7rem_minmax(12rem,1fr)_auto]">
        <div class="space-y-1.5">
          <label class="text-sm font-medium">{{ t("admin.invitation.count") }}</label>
          <Input v-model.number="form.count" type="number" min="1" class="w-full" />
        </div>
        <div class="space-y-1.5">
          <label class="text-sm font-medium">{{ t("admin.invitation.maxUses") }}</label>
          <Input v-model.number="form.maxUses" type="number" min="-1" class="w-full" />
        </div>
        <div class="space-y-1.5">
          <label class="text-sm font-medium">{{ t("admin.invitation.expiresInDays") }}</label>
          <Input v-model.number="form.expiresInDays" type="number" min="0" class="w-full" />
        </div>
        <div class="col-span-2 space-y-1.5 sm:col-span-3 xl:col-span-1">
          <label class="text-sm font-medium">{{ t("admin.invitation.note") }}</label>
          <Input v-model="form.note" :placeholder="t('admin.invitation.notePlaceholder')" />
        </div>
        <Button
          class="col-span-2 w-full sm:col-span-3 sm:w-fit xl:col-span-1 xl:self-end"
          :disabled="generating"
          @click="generate"
        >
          <Loader2 v-if="generating" class="size-4 animate-spin" />
          {{ t("admin.invitation.generate") }}
        </Button>
      </div>
    </section>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else-if="userIdFilter != null" class="space-y-1">
      <div v-for="usage in userUsages" :key="usage.id" class="border-b border-border/40 py-3 first:border-t">
        <div class="flex flex-col items-start gap-1 sm:flex-row sm:items-center sm:justify-between">
          <span class="font-medium">{{ usage.username ?? `#${usage.userId}` }}</span>
          <span class="text-xs text-muted-foreground">{{ formatDate(usage.registeredAt) }}</span>
        </div>
        <div class="mt-1 flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
          <span class="font-mono text-xs">{{ usage.code }}</span>
          <span>{{ usage.email ?? "--" }}</span>
        </div>
      </div>
      <p v-if="!userUsages.length" class="py-8 text-center text-sm text-muted-foreground">
        {{ t("admin.invitation.noUsages") }}
      </p>
      <div v-if="total > PAGE_SIZE" class="flex items-center justify-between pt-2">
        <span class="text-xs text-muted-foreground">
          {{ page * PAGE_SIZE + 1 }}-{{ Math.min((page + 1) * PAGE_SIZE, total) }} / {{ total }}
        </span>
        <div class="flex gap-1">
          <Button size="icon-sm" variant="outline" :disabled="page <= 0" @click="previousPage">
            <ChevronLeft class="size-3.5" />
          </Button>
          <Button size="icon-sm" variant="outline" :disabled="page >= totalPages - 1" @click="nextPage">
            <ChevronRight class="size-3.5" />
          </Button>
        </div>
      </div>
    </div>

    <div v-else class="space-y-1">
      <div
        v-for="code in codes"
        :key="code.id"
        class="flex flex-col gap-3 border-b border-border/40 py-3 first:border-t sm:flex-row sm:items-center sm:gap-4"
      >
        <div class="min-w-0 flex-1">
          <div class="flex flex-wrap items-center gap-2">
            <span class="font-mono font-medium">{{ code.code }}</span>
            <Badge :variant="code.enabled ? 'secondary' : 'destructive'" class="text-xs">
              {{ code.enabled ? t("admin.invitation.enabled") : t("admin.invitation.disabled") }}
            </Badge>
            <span v-if="code.metadata?.note" class="text-xs text-muted-foreground">{{ code.metadata.note }}</span>
          </div>
          <div class="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-0.5 text-sm text-muted-foreground">
            <span>{{ t("admin.invitation.uses") }}: {{ usesText(code) }}</span>
            <span>{{ t("admin.invitation.expiresAt") }}: {{ expiresText(code) }}</span>
          </div>
        </div>

        <div class="flex flex-wrap items-center gap-1.5 self-start sm:shrink-0 sm:self-auto sm:flex-nowrap sm:gap-2">
          <Button size="sm" variant="ghost" @click="openUsages(code)">
            <Users class="size-4" />{{ t("admin.invitation.viewUsages") }}
          </Button>
          <Button size="sm" :variant="code.enabled ? 'outline' : 'default'" @click="toggleEnabled(code)">
            {{ code.enabled ? t("admin.invitation.disabled") : t("admin.invitation.enabled") }}
          </Button>
          <Button size="sm" variant="ghost" @click="remove(code)">
            <Trash2 class="size-4 text-destructive" />
          </Button>
        </div>
      </div>

      <p v-if="!codes.length" class="py-8 text-center text-muted-foreground">
        {{ t("admin.invitation.noCodes") }}
      </p>

      <div v-if="total > PAGE_SIZE" class="mt-3 flex items-center justify-between">
        <span class="text-xs text-muted-foreground">
          {{ page * PAGE_SIZE + 1 }}-{{ Math.min((page + 1) * PAGE_SIZE, total) }} / {{ total }}
        </span>
        <div class="flex gap-1">
          <Button size="icon-sm" variant="outline" :disabled="page <= 0" @click="previousPage">
            <ChevronLeft class="size-3.5" />
          </Button>
          <Button size="icon-sm" variant="outline" :disabled="page >= totalPages - 1" @click="nextPage">
            <ChevronRight class="size-3.5" />
          </Button>
        </div>
      </div>
    </div>

    <!-- Usage trace dialog -->
    <Dialog v-model:open="usagesOpen">
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{{ t("admin.invitation.usagesTitle") }}</DialogTitle>
          <DialogDescription v-if="activeCode" class="font-mono">{{ activeCode.code }}</DialogDescription>
        </DialogHeader>
        <div v-if="usagesLoading" class="flex items-center justify-center py-8">
          <Loader2 class="size-5 animate-spin text-muted-foreground" />
        </div>
        <div v-else class="space-y-2">
          <div v-for="usage in usages" :key="usage.id" class="border-b border-border/30 px-1 py-2.5 last:border-b-0">
            <div class="flex flex-col items-start gap-1 sm:flex-row sm:items-center sm:justify-between">
              <span class="font-medium">{{ usage.username ?? `#${usage.userId}` }}</span>
              <span class="text-sm text-muted-foreground">{{ formatDate(usage.registeredAt) }}</span>
            </div>
            <div class="text-sm text-muted-foreground">{{ usage.email ?? "--" }}</div>
          </div>
          <p v-if="!usages.length" class="py-6 text-center text-muted-foreground">
            {{ t("admin.invitation.noUsages") }}
          </p>
          <div v-if="usageTotal > PAGE_SIZE" class="flex items-center justify-between pt-2">
            <span class="text-xs text-muted-foreground">
              {{ usagePage * PAGE_SIZE + 1 }}-{{ Math.min((usagePage + 1) * PAGE_SIZE, usageTotal) }} / {{ usageTotal }}
            </span>
            <div class="flex gap-1">
              <Button size="icon-sm" variant="outline" :disabled="usagePage <= 0" @click="previousUsagePage">
                <ChevronLeft class="size-3.5" />
              </Button>
              <Button
                size="icon-sm"
                variant="outline"
                :disabled="usagePage >= usageTotalPages - 1"
                @click="nextUsagePage"
              >
                <ChevronRight class="size-3.5" />
              </Button>
            </div>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  </div>
</template>
