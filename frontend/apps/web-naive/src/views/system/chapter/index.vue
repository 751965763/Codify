<script setup lang="ts">
defineOptions({ name: 'Chapters' });
import { h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { NButton, NIcon, NSpace, NTag, NTooltip } from 'naive-ui';
import { useDialog, useMessage } from 'naive-ui';
import {
  createChapter,
  deleteChapter,
  listChapters,
  updateChapter,
} from '#/api/system/chapter';
import type {
  ChapterCreateRequest,
  ChapterDTO,
  ChapterUpdateRequest,
} from '#/api/system/chapter';
import { DeleteIcon, EditIcon, SearchIcon } from '../../shellforge/icons';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 查询 + 结果列表 =====================
const keyword = ref('');
const loading = ref(false);
const tableData = ref<ChapterDTO[]>([]);

/** 加载章节列表并按关键字（章节名称）过滤。 */
async function loadData() {
  loading.value = true;
  try {
    const list = await listChapters();
    const kw = keyword.value.trim().toLowerCase();
    tableData.value = kw
      ? list.filter((item) => item.name?.toLowerCase().includes(kw))
      : list;
  } catch {
    tableData.value = [];
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  loadData();
}

// ===================== 表单弹窗（新增/编辑复用） =====================
const formVisible = ref(false);
const editingId = ref<number | null>(null);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);

interface FormState extends ChapterCreateRequest {
  id?: number;
}

const formState = reactive<FormState>({
  name: '',
  description: '',
  sort: 0,
  status: 1,
});

function resetForm() {
  Object.assign(formState, {
    id: undefined,
    name: '',
    description: '',
    sort: 0,
    status: 1,
  });
  formRef.value?.restoreValidation();
}

function openCreate() {
  editingId.value = null;
  resetForm();
  formVisible.value = true;
}

/** 打开编辑弹窗并回填表单（含 id）。 */
function openEdit(record: ChapterDTO) {
  editingId.value = record.id;
  Object.assign(formState, {
    id: record.id,
    name: record.name,
    description: record.description ?? '',
    sort: record.sort ?? 0,
    status: record.status ?? 1,
  });
  formVisible.value = true;
}

async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  submitting.value = true;
  try {
    if (editingId.value != null) {
      const payload: ChapterUpdateRequest = {
        name: formState.name,
        description: formState.description || undefined,
        sort: formState.sort,
        status: formState.status,
      };
      await updateChapter(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: ChapterCreateRequest = {
        name: formState.name,
        description: formState.description || undefined,
        sort: formState.sort,
        status: formState.status,
      };
      await createChapter(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    loadData();
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 删除 =====================
function handleDelete(record: ChapterDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除章节「${record.name}」吗？若该章节下仍有卡片将被拒绝删除。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteChapter(record.id);
      message.success('已删除');
      loadData();
    },
  });
}

// ===================== 表格列 =====================
const columns: DataTableColumns<ChapterDTO> = [
  {
    title: '排序',
    key: 'sort',
    width: 80,
    render: (row) => row.sort ?? 0,
  },
  {
    title: '章节名称',
    key: 'name',
    minWidth: 200,
  },
  {
    title: '描述',
    key: 'description',
    minWidth: 240,
    render: (row) => row.description || '-',
  },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: (row) =>
      h(
        NTag,
        {
          type: row.status === 1 ? 'success' : 'default',
          size: 'small',
          bordered: false,
        },
        { default: () => (row.status === 1 ? '启用' : '禁用') },
      ),
  },
  {
    title: '操作',
    key: 'action',
    width: 120,
    fixed: 'right',
    render: (row) =>
      h(NSpace, null, () => [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  {
                    text: true,
                    type: 'primary',
                    size: 'small',
                    onClick: () => openEdit(row),
                  },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective!, 'chapter:update']],
              ),
            default: () => '编辑',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  {
                    text: true,
                    size: 'small',
                    type: 'error',
                    onClick: () => handleDelete(row),
                  },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective!, 'chapter:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

// 初始化：setup 顶层直接加载（对齐 exam-question 页）
loadData();
</script>

<template>
  <div class="p-4">
    <!-- 搜索栏 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-input
        v-model:value="keyword"
        placeholder="按章节名称搜索"
        clearable
        style="width: 260px"
        @keydown.enter="handleSearch"
      >
        <template #prefix><n-icon><SearchIcon /></n-icon></template>
      </n-input>
      <n-button  v-access="'chapter:add'" type="primary" @click="openCreate">新增章节</n-button>
      <n-button  v-access="'chapter:list'"  @click="handleSearch">搜索</n-button>
    </div>

    <!-- 查询结果列表（含操作列：编辑/删除） -->
    <n-data-table
      :columns="columns"
      :data="tableData"
      :loading="loading"
      :row-key="(row: ChapterDTO) => row.id"
      :bordered="false"
      size="small"
    />

    <!-- 新增/编辑弹窗 -->
    <n-modal
      v-model:show="formVisible"
      preset="dialog"
      :title="editingId != null ? '编辑章节' : '新增章节'"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '480px' }"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <n-form-item
          label="章节名称"
          path="name"
          :rule="{ required: true, message: '请输入章节名称' }"
        >
          <n-input
            v-model:value="formState.name"
            placeholder="如：第一章 Linux 基础"
            :maxlength="128"
            clearable
          />
        </n-form-item>
        <n-form-item label="排序" path="sort">
          <n-input-number
            v-model:value="formState.sort"
            :min="0"
            placeholder="数字越小越靠前"
            style="width: 100%"
          />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-radio-group v-model:value="formState.status">
            <n-radio :value="1">启用</n-radio>
            <n-radio :value="0">禁用</n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item label="描述" path="description">
          <n-input
            v-model:value="formState.description"
            type="textarea"
            :rows="3"
            placeholder="可选"
          />
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>
