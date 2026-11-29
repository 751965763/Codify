<script setup lang="ts">
/**
 * ${esc.lineComment(names.menuName)} 管理页（由 Codify 代码生成器生成）。
 *
 * 职责分离：
 * - index.vue                列表查询 + 搜索 + 分页 + 删除
 * - ${names.pascalName}FormModal.vue  新增 / 编辑表单弹窗
 *
 * 通信约定：子组件通过 v-model:open 控制显隐，@saved 通知刷新。
 */
defineOptions({ name: '${names.defineOptionsName}' });
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import { NButton, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import { delete${names.camelName?cap_first}, page${names.camelName?cap_first}s } from '#/api/system/${names.kebabName}';
import type { ${names.pascalName}DTO } from '#/api/system/${names.kebabName}';
import ${names.pascalName}FormModal from './${names.pascalName}FormModal.vue';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 列表查询 =====================
const loading = ref(false);
const keyword = ref('');
const data = ref<${names.pascalName}DTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

async function load() {
  loading.value = true;
  try {
    const res = await page${names.camelName?cap_first}s({
      keyword: keyword.value || undefined,
      current: current.value,
      size: pageSize.value,
    });
    data.value = res?.records ?? [];
    total.value = res?.total ?? 0;
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handlePageChange(page: number, size: number) {
  current.value = page;
  pageSize.value = size;
  load();
}

function handleSearch() {
  current.value = 1;
  load();
}

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 30, 40, 50],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${'$'}{itemCount} 条`,
}));

// ===================== 弹窗控制 =====================
const formVisible = ref(false);
const editing${names.pascalName} = ref<${names.pascalName}DTO | null>(null);

function openCreate() {
  editing${names.pascalName}.value = null;
  formVisible.value = true;
}

function openEdit(row: ${names.pascalName}DTO) {
  editing${names.pascalName}.value = row;
  formVisible.value = true;
}

function handleDelete(row: ${names.pascalName}DTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定删除「${'$'}{row.${pk.javaName}}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await delete${names.camelName?cap_first}(row.${pk.javaName});
      message.success('已删除');
      load();
    },
  });
}

// ===================== 表格列 =====================
<#assign hasStatus = false>
<#list cols as col><#if col.javaName == 'status'><#assign hasStatus = true></#if></#list>
const columns = computed<DataTableColumns<${names.pascalName}DTO>>(() => [
  { title: 'ID', key: '${pk.javaName}', width: 80 },
<#list cols as col>  { title: '${esc.jsString(col.comment!col.javaName)}', key: '${col.javaName}', ellipsis: true },
</#list><#if hasStatus>  {
    title: '状态',
    key: 'status',
    width: 90,
    align: 'center',
    render: (row: ${names.pascalName}DTO) =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error' },
        () => (row.status === 1 ? '启用' : '禁用'),
      ),
  },
</#if>  {
    title: '操作',
    key: 'actions',
    width: 200,
    align: 'center',
    fixed: 'right',
    render: (row) =>
      h(NSpace, { justify: 'center' }, () => [
        withDirectives(
          h(
            NButton,
            {
              size: 'small',
              type: 'primary',
              quaternary: true,
              onClick: () => openEdit(row),
            },
            { default: () => '编辑' },
          ),
          [[accessDirective!, '${names.permissionPrefix}:update']],
        ),
        withDirectives(
          h(
            NButton,
            {
              size: 'small',
              type: 'error',
              quaternary: true,
              onClick: () => handleDelete(row),
            },
            { default: () => '删除' },
          ),
          [[accessDirective!, '${names.permissionPrefix}:delete']],
        ),
      ]),
  },
]);

// 初始化：setup 顶层直接加载（对齐章节页约定，避免 KeepAlive 下 onMounted 时机问题）
load();
</script>

<template>
  <div class="p-4">
    <!-- 搜索行 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-input
        v-model:value="keyword"
        placeholder="按关键词搜索"
        clearable
        style="width: 240px"
        @keydown.enter="handleSearch"
      />
      <n-button v-access="'${names.permissionPrefix}:list'" @click="handleSearch">
        搜索
      </n-button>
      <n-button v-access="'${names.permissionPrefix}:add'" type="primary" @click="openCreate">
        新增${esc.htmlText(names.menuName)}
      </n-button>
    </div>

    <!-- 查询结果列表（含操作列） -->
    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      :row-key="(row: ${names.pascalName}DTO) => row.${pk.javaName}"
      :bordered="false"
      size="small"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
    />

    <!-- 新增 / 编辑弹窗 -->
    <${names.pascalName}FormModal
      v-model:open="formVisible"
      :${names.kebabName}="editing${names.pascalName}"
      @saved="load"
    />
  </div>
</template>
