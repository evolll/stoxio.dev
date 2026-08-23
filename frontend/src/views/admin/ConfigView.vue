<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { adminApi } from "@/lib/services";
import type { ConfigItemVo } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { ChevronDown, Loader2, RotateCcw, Save, Search } from "lucide-vue-next";

const { t } = useI18n();

/**
 * Declared order of the top-level config groups. The first dotted segment of a key picks the
 * group; any prefix not listed here falls into the trailing "other" bucket so a newly added
 * backend key is never silently dropped.
 */
const GROUP_ORDER = ["agent", "database", "server", "mail", "registration", "market"] as const;

interface ConfigGroup {
    prefix: string;
    items: ConfigItemVo[];
}

const items = ref<ConfigItemVo[]>([]);
const loading = ref(false);
const error = ref("");
const drafts = reactive<Record<string, string>>({});
const originals = reactive<Record<string, string>>({});
const savingKeys = reactive<Record<string, boolean>>({});
const savingGroups = reactive<Record<string, boolean>>({});
const savingAll = ref(false);
const collapsed = reactive<Record<string, boolean>>({});
const keyword = ref("");

function prefixOf(key: string): string {
    const first = key.split(".")[0];
    return GROUP_ORDER.includes(first as (typeof GROUP_ORDER)[number]) ? first : "other";
}

function groupTitle(prefix: string): string {
    return t(`admin.configGroups.${prefix}`);
}

/**
 * True when the item carries an unsaved edit. A secret only counts as changed once the admin
 * typed something, since its current value is never echoed back.
 */
function isChanged(it: ConfigItemVo): boolean {
    if (it.secret) {
        return (drafts[it.key]?.length ?? 0) > 0;
    }
    return drafts[it.key] !== originals[it.key];
}

const filteredItems = computed(() => {
    const kw = keyword.value.trim().toLowerCase();
    if (!kw) {
        return items.value;
    }
    return items.value.filter(
        (it) => it.key.toLowerCase().includes(kw) || (it.description ?? "").toLowerCase().includes(kw),
    );
});

const groups = computed<ConfigGroup[]>(() => {
    const byPrefix = new Map<string, ConfigItemVo[]>();
    for (const it of filteredItems.value) {
        const prefix = prefixOf(it.key);
        const bucket = byPrefix.get(prefix);
        if (bucket) {
            bucket.push(it);
        } else {
            byPrefix.set(prefix, [it]);
        }
    }
    const ordered: ConfigGroup[] = [];
    for (const prefix of [...GROUP_ORDER, "other"]) {
        const bucket = byPrefix.get(prefix);
        if (bucket) {
            ordered.push({ prefix, items: bucket });
        }
    }
    return ordered;
});

const hasChanges = computed(() => items.value.some(isChanged));

function groupChangedCount(group: ConfigGroup): number {
    return group.items.filter(isChanged).length;
}

async function load() {
    loading.value = true;
    error.value = "";
    try {
        items.value = await adminApi.config();
        for (const it of items.value) {
            const val = it.secret ? "" : (it.value ?? "");
            drafts[it.key] = val;
            originals[it.key] = val;
        }
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("admin.loadFailed");
    } finally {
        loading.value = false;
    }
}

/**
 * Persists a single item, then refreshes only that row's baseline so a saved secret stops
 * reading as "changed" without reloading the whole page.
 */
async function saveItem(item: ConfigItemVo) {
    if (!isChanged(item)) {
        return;
    }
    savingKeys[item.key] = true;
    try {
        await adminApi.setConfig(item.key, drafts[item.key] ?? "");
        await refreshItem(item.key);
        toast.success(t("admin.configSaved"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    } finally {
        savingKeys[item.key] = false;
    }
}

async function saveGroup(group: ConfigGroup) {
    const changed = group.items.filter(isChanged);
    if (changed.length === 0) {
        return;
    }
    savingGroups[group.prefix] = true;
    try {
        for (const item of changed) {
            await adminApi.setConfig(item.key, drafts[item.key] ?? "");
        }
        await load();
        toast.success(t("admin.configSaved"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    } finally {
        savingGroups[group.prefix] = false;
    }
}

async function saveAll() {
    const changed = items.value.filter(isChanged);
    if (changed.length === 0) {
        return;
    }
    savingAll.value = true;
    try {
        for (const item of changed) {
            await adminApi.setConfig(item.key, drafts[item.key] ?? "");
        }
        await load();
        toast.success(t("admin.configSaved"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    } finally {
        savingAll.value = false;
    }
}

async function refreshItem(key: string) {
    const fresh = await adminApi.config();
    const updated = fresh.find((it) => it.key === key);
    if (!updated) {
        return;
    }
    const idx = items.value.findIndex((it) => it.key === key);
    if (idx >= 0) {
        items.value[idx] = updated;
    }
    const val = updated.secret ? "" : (updated.value ?? "");
    drafts[key] = val;
    originals[key] = val;
}

async function reset(item: ConfigItemVo) {
    try {
        await adminApi.resetConfig(item.key);
        await refreshItem(item.key);
        toast.success(t("admin.configReset"));
    } catch (e) {
        toast.error(e instanceof Error ? e.message : t("admin.updateFailed"));
    }
}

function toggleGroup(prefix: string) {
    collapsed[prefix] = !collapsed[prefix];
}

onMounted(load);
</script>

<template>
  <div>
    <div
      class="sticky top-14 z-20 -mx-4 mb-4 flex items-center gap-3 border-b border-border/60 bg-background/90 px-4 py-2.5 backdrop-blur-sm sm:-mx-6 sm:px-6"
    >
      <div class="relative max-w-xs flex-1">
        <Search class="absolute left-2.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input v-model="keyword" :placeholder="t('admin.configSearch')" class="pl-8" />
      </div>
      <p v-if="error" class="text-sm text-destructive">{{ error }}</p>
      <Button size="sm" class="ml-auto" :disabled="savingAll || !hasChanges" @click="saveAll">
        <Loader2 v-if="savingAll" class="size-3.5 animate-spin" />
        <Save v-else class="size-3.5" />
        <span class="ml-1">{{ t("admin.configSaveAll") }}</span>
      </Button>
    </div>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="space-y-4">
      <section v-for="group in groups" :key="group.prefix">
        <!-- Group header: collapse toggle + change count + save-group -->
        <div class="flex items-center gap-2 border-b border-border/60 pb-2">
          <button
            type="button"
            class="hover-surface flex items-center gap-1.5 rounded-md px-1.5 py-1 text-sm font-medium"
            @click="toggleGroup(group.prefix)"
          >
            <ChevronDown class="size-4 transition-transform" :class="collapsed[group.prefix] ? '-rotate-90' : ''" />
            <span>{{ groupTitle(group.prefix) }}</span>
            <span class="text-xs text-muted-foreground">({{ group.items.length }})</span>
          </button>
          <Badge v-if="groupChangedCount(group) > 0" variant="secondary" class="text-[10px]">
            {{ t("admin.configUnsaved", { n: groupChangedCount(group) }) }}
          </Badge>
          <Button
            v-if="groupChangedCount(group) > 0"
            size="sm"
            variant="outline"
            class="ml-auto"
            :disabled="savingGroups[group.prefix]"
            @click="saveGroup(group)"
          >
            <Loader2 v-if="savingGroups[group.prefix]" class="size-3.5 animate-spin" />
            <Save v-else class="size-3.5" />
            <span class="ml-1">{{ t("admin.configSaveGroup") }}</span>
          </Button>
        </div>

        <div v-show="!collapsed[group.prefix]" class="mt-2 space-y-2">
          <div
            v-for="item in group.items"
            :key="item.key"
            class="rounded-lg px-4 py-3 transition-colors hover:bg-accent/50"
          >
            <div class="flex items-center gap-2">
              <code class="text-sm font-medium">{{ item.key }}</code>
              <Badge v-if="item.secret" variant="destructive" class="text-[10px]">secret</Badge>
              <Badge variant="secondary" class="text-[10px]">{{ item.source }}</Badge>
              <span v-if="item.secret" class="text-xs text-muted-foreground">
                {{ item.value ? t("admin.configSecretSet") : t("admin.configSecretUnset") }}
              </span>
            </div>
            <p v-if="item.description" class="mt-1 text-sm text-muted-foreground">{{ item.description }}</p>

            <div class="mt-2 flex items-center gap-2">
              <Input
                v-model="drafts[item.key]"
                :type="item.secret ? 'password' : 'text'"
                :placeholder="item.secret ? t('admin.newValuePlaceholder') : (item.value ?? '')"
                @keyup.enter="saveItem(item)"
              />
              <Button size="sm" :disabled="savingKeys[item.key] || !isChanged(item)" @click="saveItem(item)">
                <Loader2 v-if="savingKeys[item.key]" class="size-3.5 animate-spin" />
                <Save v-else class="size-3.5" />
              </Button>
              <Tooltip>
                <TooltipTrigger as-child>
                  <Button variant="ghost" size="icon-sm" :aria-label="t('admin.reset')" @click="reset(item)">
                    <RotateCcw class="size-3.5" />
                  </Button>
                </TooltipTrigger>
                <TooltipContent>{{ t("admin.reset") }}</TooltipContent>
              </Tooltip>
            </div>
          </div>
        </div>
      </section>

      <p v-if="!groups.length" class="py-8 text-center text-muted-foreground">--</p>
    </div>
  </div>
</template>
