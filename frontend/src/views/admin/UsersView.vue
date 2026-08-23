<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { adminApi } from "@/lib/services";
import type { UserRole, UserStatus, UserVo } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { ChevronLeft, ChevronRight, Loader2, Plus, Search } from "lucide-vue-next";

const { t } = useI18n();
const router = useRouter();
const PAGE_SIZE = 25;

const STATUS_OPTIONS: UserStatus[] = ["ACTIVE", "DISABLED", "LOCKED", "CANCELED"];

const users = ref<UserVo[]>([]);
const keyword = ref("");
const loading = ref(false);
const error = ref("");
const page = ref(0);
const total = ref(0);
const totalPages = ref(0);
const createOpen = ref(false);
const creating = ref(false);
const createForm = reactive({
    username: "",
    email: "",
    password: "",
    role: "USER" as UserRole,
});

async function load() {
    loading.value = true;
    error.value = "";
    try {
        const result = await adminApi.users(page.value, PAGE_SIZE, keyword.value.trim() || undefined);
        users.value = result?.content ?? [];
        total.value = result?.total ?? 0;
        totalPages.value = result?.totalPages ?? Math.ceil((result?.total ?? 0) / PAGE_SIZE);
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

function search() {
    page.value = 0;
    load();
}

function clearSearch() {
    keyword.value = "";
    search();
}

function openCreate() {
    createForm.username = "";
    createForm.email = "";
    createForm.password = "";
    createForm.role = "USER";
    createOpen.value = true;
}

async function createUser() {
    if (creating.value || !createForm.username.trim() || !createForm.email.trim() || !createForm.password) {
        return;
    }
    creating.value = true;
    try {
        await adminApi.createUser({
            username: createForm.username.trim(),
            email: createForm.email.trim(),
            password: createForm.password,
            role: createForm.role,
        });
        createOpen.value = false;
        toast.success(t("admin.userCreated"));
        page.value = 0;
        await load();
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.userCreateFailed"));
    } finally {
        creating.value = false;
    }
}

function statusText(status: UserStatus): string {
    return t(`admin.userStatus.${status}`);
}

function statusVariant(status: UserStatus): "default" | "secondary" | "destructive" | "outline" {
    switch (status) {
        case "ACTIVE":
            return "secondary";
        case "LOCKED":
            return "outline";
        default:
            return "destructive";
    }
}

async function changeStatus(u: UserVo, status: UserStatus) {
    if (status === u.status) {
        return;
    }
    try {
        const updated = await adminApi.setUserStatus(u.userId, status);
        Object.assign(u, updated);
        toast.success(t("admin.userUpdated"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
        await load();
    }
}

async function changeRole(u: UserVo, role: UserRole) {
    if (role === u.role) {
        return;
    }
    try {
        const updated = await adminApi.setUserRole(u.userId, role);
        Object.assign(u, updated);
        toast.success(t("admin.userUpdated"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
        await load();
    }
}

function formatDate(dateStr: string): string {
    return new Date(dateStr).toLocaleString();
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

onMounted(load);
</script>

<template>
  <div class="space-y-4">
    <div
      class="sticky top-14 z-20 -mx-4 flex flex-wrap items-center gap-2 border-b border-border/60 bg-background/90 px-4 py-2.5 backdrop-blur-sm sm:-mx-6 sm:px-6"
    >
      <form class="flex min-w-0 flex-1 items-center gap-2 sm:max-w-md" @submit.prevent="search">
        <Input v-model="keyword" :placeholder="t('admin.userSearchPlaceholder')" />
        <Button type="submit" variant="outline" size="sm">
          <Search class="size-3.5" />
          {{ t("admin.search") }}
        </Button>
        <Button v-if="keyword" type="button" variant="ghost" size="sm" @click="clearSearch">
          {{ t("admin.clearFilter") }}
        </Button>
      </form>
      <Button size="sm" @click="openCreate">
        <Plus class="size-3.5" />
        {{ t("admin.createUser") }}
      </Button>
    </div>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-1">
      <div
        v-for="u in users"
        :key="u.userId"
        class="row-hover flex cursor-pointer flex-col gap-3 rounded-md px-3 py-3 transition-colors sm:flex-row sm:items-center sm:gap-4"
        @click="router.push({ name: 'admin-user-detail', params: { userId: u.userId } })"
      >
        <div class="min-w-0 flex-1">
          <div class="flex flex-wrap items-center gap-2">
            <span class="font-medium">{{ u.username }}</span>
            <Badge variant="outline" class="text-xs">{{ t(`admin.roles.${u.role}`) }}</Badge>
            <Badge :variant="statusVariant(u.status)" class="text-xs">{{ statusText(u.status) }}</Badge>
          </div>
          <div class="mt-0.5 flex flex-col gap-0.5 text-sm text-muted-foreground sm:flex-row sm:items-center sm:gap-3">
            <span class="truncate">{{ u.email || "—" }}</span>
            <span class="shrink-0 text-xs">{{ formatDate(u.createdAt) }}</span>
          </div>
        </div>

        <div class="flex w-full shrink-0 items-center gap-2 sm:w-auto" @click.stop>
          <Select :model-value="u.role" @update:model-value="changeRole(u, $event as UserRole)">
            <SelectTrigger class="h-9 min-w-0 flex-1 gap-1 px-2 text-sm sm:w-auto sm:flex-none">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="USER">{{ t("admin.roleUser") }}</SelectItem>
              <SelectItem value="ADMIN">{{ t("admin.roleAdmin") }}</SelectItem>
            </SelectContent>
          </Select>

          <Select :model-value="u.status" @update:model-value="changeStatus(u, $event as UserStatus)">
            <SelectTrigger class="h-9 min-w-0 flex-1 gap-1 px-2 text-sm sm:w-auto sm:flex-none">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem v-for="s in STATUS_OPTIONS" :key="s" :value="s">{{ statusText(s) }}</SelectItem>
            </SelectContent>
          </Select>
        </div>
      </div>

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

      <p v-if="!users.length" class="py-8 text-center text-sm text-muted-foreground">
        {{ keyword ? t("admin.userSearchEmpty") : t("admin.userEmpty") }}
      </p>
    </div>

    <Dialog v-model:open="createOpen">
      <DialogContent class="max-w-md">
        <DialogHeader>
          <DialogTitle>{{ t("admin.createUser") }}</DialogTitle>
        </DialogHeader>
        <div class="space-y-3">
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("auth.username") }}</label>
            <Input v-model="createForm.username" autocomplete="off" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("auth.email") }}</label>
            <Input v-model="createForm.email" type="email" autocomplete="off" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("auth.password") }}</label>
            <Input v-model="createForm.password" type="password" autocomplete="new-password" />
          </div>
          <div class="space-y-1.5">
            <label class="text-sm font-medium">{{ t("admin.role") }}</label>
            <Select v-model="createForm.role">
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="USER">{{ t("admin.roleUser") }}</SelectItem>
                <SelectItem value="ADMIN">{{ t("admin.roleAdmin") }}</SelectItem>
              </SelectContent>
            </Select>
          </div>
        </div>
        <DialogFooter>
          <Button variant="outline" :disabled="creating" @click="createOpen = false">
            {{ t("common.cancel") }}
          </Button>
          <Button
            :disabled="creating || !createForm.username.trim() || !createForm.email.trim() || !createForm.password"
            @click="createUser"
          >
            <Loader2 v-if="creating" class="size-3.5 animate-spin" />
            {{ t("admin.createUser") }}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  </div>
</template>
