<script setup lang="ts">
import { onMounted, ref, shallowRef } from "vue";
import { useI18n } from "vue-i18n";
import { toast } from "vue-sonner";
import { Loader2, Plus } from "lucide-vue-next";
import { adminApi } from "@/lib/services";
import type { AdminAiModelRequest, AdminAiModelVo } from "@/lib/types";
import { Button } from "@/components/ui/button";
import ModelProfileEditor from "@/components/admin/models/ModelProfileEditor.vue";
import ModelProfileList from "@/components/admin/models/ModelProfileList.vue";

const { t } = useI18n();

const models = ref<AdminAiModelVo[]>([]);
const loading = shallowRef(false);
const saving = shallowRef(false);
const editorOpen = shallowRef(false);
const editingModel = shallowRef<AdminAiModelVo | null>(null);

async function load() {
    loading.value = true;
    try {
        models.value = sortModels(await adminApi.models());
    } catch {
        toast.error(t("admin.loadFailed"));
    } finally {
        loading.value = false;
    }
}

function startCreate() {
    editingModel.value = null;
    editorOpen.value = true;
}

function startEdit(model: AdminAiModelVo) {
    editingModel.value = model;
    editorOpen.value = true;
}

function closeEditor() {
    if (saving.value) {
        return;
    }
    editorOpen.value = false;
    editingModel.value = null;
}

async function save(request: AdminAiModelRequest) {
    saving.value = true;
    try {
        const current = editingModel.value;
        const updated = current
            ? await adminApi.updateModel(current.resourceId, request)
            : await adminApi.createModel(request);
        replaceModel(updated);
        editorOpen.value = false;
        editingModel.value = null;
        toast.success(t("admin.saved"));
    } catch {
        toast.error(t("admin.saveFailed"));
    } finally {
        saving.value = false;
    }
}

async function setEnabled(model: AdminAiModelVo, enabled: boolean) {
    saving.value = true;
    try {
        replaceModel(await adminApi.setModelEnabled(model.resourceId, enabled));
        toast.success(t("admin.saved"));
    } catch {
        toast.error(t("admin.saveFailed"));
    } finally {
        saving.value = false;
    }
}

async function setDefault(model: AdminAiModelVo) {
    saving.value = true;
    try {
        await adminApi.setDefaultModel(model.resourceId);
        await load();
        toast.success(t("admin.saved"));
    } catch {
        toast.error(t("admin.saveFailed"));
    } finally {
        saving.value = false;
    }
}

async function disable(model: AdminAiModelVo) {
    saving.value = true;
    try {
        replaceModel(await adminApi.disableModel(model.resourceId));
        toast.success(t("admin.saved"));
    } catch {
        toast.error(t("admin.saveFailed"));
    } finally {
        saving.value = false;
    }
}

async function reorder(resourceIds: string[]) {
    saving.value = true;
    try {
        models.value = sortModels(await adminApi.reorderModels(resourceIds));
    } catch {
        toast.error(t("admin.saveFailed"));
    } finally {
        saving.value = false;
    }
}

function replaceModel(updated: AdminAiModelVo) {
    const index = models.value.findIndex((model) => model.resourceId === updated.resourceId);
    if (index < 0) {
        models.value = sortModels([...models.value, updated]);
        return;
    }
    const next = [...models.value];
    next[index] = updated;
    models.value = sortModels(next);
}

function sortModels(values: AdminAiModelVo[]): AdminAiModelVo[] {
    return [...values].sort((left, right) => left.order - right.order);
}

onMounted(load);
</script>

<template>
  <div class="space-y-4">
    <div class="flex items-center justify-end">
      <Button size="sm" @click="startCreate">
        <Plus class="size-4" />
        {{ t("admin.modelsNew") }}
      </Button>
    </div>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <ModelProfileList
      v-else
      :models="models"
      :busy="saving"
      @edit="startEdit"
      @set-default="setDefault"
      @set-enabled="setEnabled"
      @disable="disable"
      @reorder="reorder"
    />

    <ModelProfileEditor :open="editorOpen" :model="editingModel" :saving="saving" @close="closeEditor" @save="save" />
  </div>
</template>
