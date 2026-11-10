<script setup lang="ts">
defineOptions({ name: 'CardsKnowledgepoints' });
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst, PaginationProps } from 'naive-ui';
import { NButton, NIcon, NTooltip, NSpace, useDialog, useMessage } from 'naive-ui';
import {
  createKnowledgePoint,
  deleteKnowledgePoint,
  pageKnowledgePoints,
  updateKnowledgePoint,
} from '#/api/system/knowledge-point';
import type {
  KnowledgePointCreateRequest,
  KnowledgePointDTO,
} from '#/api/system/knowledge-point';
import { EditIcon, DeleteIcon, SearchIcon } from '../../shellforge/icons';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 查询 + 结果列表 =====================
const keyword = ref('');
const loading = ref(false);
const tableData = ref<KnowledgePointDTO[]>([]);
const current = ref(1);
const pageSize = ref(10);
const itemCount = ref(0);

/** 加载知识点分页列表（按关键字搜索名称/分类）。 */
async function loadData() {
  loading.value = true;
  try {
    const res = await pageKnowledgePoints({
      keyword: keyword.value.trim() || undefined,
      current: current.value,
      size: pageSize.value,
    });
    tableData.value = res?.records ?? [];
    itemCount.value = res?.total ?? 0;
  } catch {
    tableData.value = [];
    itemCount.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 触发搜索：回到第一页后加载。 */
function handleSearch() {
  current.value = 1;
  loadData();
}

/** 翻页回调。 */
function handlePageChange(page: number) {
  current.value = page;
  loadData();
}

/** 每页条数变化回调。 */
function handlePageSizeChange(size: number) {
  pageSize.value = size;
  current.value = 1;
  loadData();
}

/** 分页配置（remote 模式：由后端分页，前端仅展示与触发回调）。 */
const pagination = computed<PaginationProps>(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: itemCount.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  prefix: () => `共 ${itemCount.value} 条`,
}));

// ===================== 新增弹窗 =====================
const formVisible = ref(false);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);
const editingId = ref<number | null>(null);
const formState = reactive<KnowledgePointCreateRequest>({
  name: '',
  description: '',
  category: '',
});

/** 重置表单并清理校验态。 */
function resetForm() {
  Object.assign(formState, {
    name: '',
    description: '',
    category: '',
  });
  formRef.value?.restoreValidation();
}

/** 打开新增对话框：仅重置表单并置位可见标记。 */
function openCreate() {
  editingId.value = null;
  resetForm();
  formVisible.value = true;
}

/** 提交新增；返回 false 阻止 dialog preset 自动关闭。 */
async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  submitting.value = true;
  try {
    if (editingId.value != null) {
      await updateKnowledgePoint(editingId.value, {
        name: formState.name,
        description: formState.description || undefined,
        category: formState.category || undefined,
      });
      message.success('已更新');
    } else {
      await createKnowledgePoint({
        name: formState.name,
        description: formState.description || undefined,
        category: formState.category || undefined,
      });
      message.success('已创建');
    }
    formVisible.value = false;
    loadData();
  } catch {
    // 错误由请求拦截器统一处理
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 编辑 / 删除 =====================
function openEdit(row: KnowledgePointDTO) {
  editingId.value = row.id;
  Object.assign(formState, {
    name: row.name,
    description: row.description ?? '',
    category: row.category ?? '',
  });
  formVisible.value = true;
}

function handleDelete(row: KnowledgePointDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定删除「${row.name}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteKnowledgePoint(row.id);
      message.success('已删除');
      loadData();
    },
  });
}

// ===================== 表格列 =====================
const columns: DataTableColumns<KnowledgePointDTO> = [
  {
    title: '名称',
    key: 'name',
    minWidth: 180,
  },
  {
    title: '分类',
    key: 'category',
    width: 140,
    render: (row) => row.category || '-',
  },
  {
    title: '描述',
    key: 'description',
    minWidth: 240,
    render: (row) => row.description || '-',
  },
  {
    title: '创建时间',
    key: 'createdAt',
    width: 180,
    render: (row) => row.createdAt || '-',
  },
  {
    title: '操作',
    key: 'actions',
    width: 150,
    align: 'center',
    fixed: 'right',
    render: (row) =>
      h(NSpace, { justify: 'center' }, () => [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, type: 'primary', size: 'small', onClick: () => openEdit(row) },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective!, 'knowledge:update']],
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
                  { text: true, type: 'error', size: 'small', onClick: () => handleDelete(row) },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective!, 'knowledge:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

// 初始化：setup 顶层直接加载（对齐 chapter 页，不使用 onMounted）
loadData();
</script>

<template>
  <div class="p-4">
    <!-- 搜索栏 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-input
        v-model:value="keyword"
        placeholder="按名称/分类搜索"
        clearable
        style="width: 260px"
        @keydown.enter="handleSearch"
      >
        <template #prefix><n-icon><SearchIcon /></n-icon></template>
      </n-input>
      <n-button type="primary" @click="handleSearch">搜索</n-button>
      <n-button @click="openCreate">新增知识点</n-button>
    </div>

    <!-- 查询结果列表（仅数据展示列，无操作列/无导出） -->
    <n-data-table
      :columns="columns"
      :data="tableData"
      :loading="loading"
      :pagination="pagination"
      remote
      :row-key="(row: KnowledgePointDTO) => row.id"
      :bordered="false"
      size="small"
      @update:page="handlePageChange"
      @update:page-size="handlePageSizeChange"
    />

    <!-- 新增知识点对话框 -->
    <n-modal
      v-model:show="formVisible"
      preset="dialog"
      :title="editingId != null ? '编辑知识点' : '新增知识点'"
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
          label="名称"
          path="name"
          :rule="{ required: true, message: '请输入名称' }"
        >
          <n-input
            v-model:value="formState.name"
            placeholder="请输入知识点名称"
            :maxlength="128"
            clearable
          />
        </n-form-item>
        <n-form-item label="分类" path="category">
          <n-input v-model:value="formState.category" placeholder="可选" />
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
