<script setup lang="ts">
/**
 * 代码生成管理页（code-gen）。
 *
 * <p>职责：
 * - 左栏：可生成数据表清单（GET /api/codegen/tables），点选行加载字段元数据
 *   （GET /api/codegen/tables/{table}/columns）。
 * - 右栏：生成选项表单 + 生成按钮（POST /api/codegen/generate），结果以表格展示。
 *
 * 通信约定：直接使用 {@code requestClient}，与后端 {@code CodeGenController} 对齐。
 * 权限门禁：列表 / 刷新依赖 {@code codegen:list}，生成按钮依赖 {@code codegen:generate}。
 */
defineOptions({ name: 'SystemCodegen' });
import { computed, ref, resolveDirective } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import {
  NButton,
  NSpace,
  NInput,
  NDataTable,
  NCard,
  NForm,
  NFormItem,
  NCheckbox,
  NInputNumber,
  useMessage,
  useDialog,
} from 'naive-ui';
import { requestClient } from '#/api/request';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 本地类型 =====================
interface CodeTable {
  tableName: string;
  tableComment: string;
}

interface CodeColumn {
  columnName: string;
  javaName: string;
  javaType: string;
  comment: string;
  nullable: boolean;
  primaryKey: boolean;
  auditField: boolean;
}

interface GeneratedFile {
  relativePath: string;
  type: string;
  content: string;
  skipped: boolean;
}

interface GenerateOptions {
  moduleName: string;
  menuName: string;
  moduleIcon: string;
  moduleSort: number;
  menuSort: number;
  genBackend: boolean;
  genFrontend: boolean;
  genSql: boolean;
  overwrite: boolean;
}

// ===================== 状态 =====================
const loadingTables = ref(false);
const loadingColumns = ref(false);
const generating = ref(false);

const tables = ref<CodeTable[]>([]);
const columns = ref<CodeColumn[]>([]);
const selectedTable = ref<string | null>(null);
const results = ref<GeneratedFile[]>([]);

const options = ref<GenerateOptions>({
  moduleName: '',
  menuName: '',
  moduleIcon: 'lucide:app-window',
  moduleSort: 50,
  menuSort: 10,
  genBackend: true,
  genFrontend: true,
  genSql: true,
  overwrite: false,
});

// ===================== 数据加载 =====================
async function loadTables() {
  loadingTables.value = true;
  try {
    const data = await requestClient.get<CodeTable[]>('/codegen/tables');
    tables.value = data ?? [];
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loadingTables.value = false;
  }
}

async function selectTable(row: CodeTable) {
  if (selectedTable.value === row.tableName) {
    return;
  }
  selectedTable.value = row.tableName;
  columns.value = [];
  results.value = [];
  loadingColumns.value = true;
  try {
    const meta = await requestClient.get<{ columns: CodeColumn[] }>(
      '/codegen/tables/' + encodeURIComponent(row.tableName) + '/columns',
    );
    columns.value = meta?.columns ?? [];
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loadingColumns.value = false;
  }
}

async function handleGenerate() {
  if (!selectedTable.value) {
    message.warning('请先在左侧选择一张数据表');
    return;
  }
  generating.value = true;
  try {
    const files = await requestClient.post<GeneratedFile[]>('/codegen/generate', {
      tableName: selectedTable.value,
      options: options.value,
    });
    results.value = files ?? [];
    const skipped = results.value.filter((f) => f.skipped).length;
    message.success(
      `生成完成：${results.value.length} 个文件（已生成 ${
        results.value.length - skipped
      }，跳过 ${skipped}）`,
    );
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    generating.value = false;
  }
}

// ===================== 表格列定义 =====================
const tableColumns = computed<DataTableColumns<CodeTable>>(() => [
  { title: '表名', key: 'tableName', width: 180, ellipsis: true },
  { title: '注释', key: 'tableComment', ellipsis: true },
]);

const columnColumns = computed<DataTableColumns<CodeColumn>>(() => [
  { title: '列名', key: 'columnName', width: 130 },
  { title: 'Java 字段', key: 'javaName', width: 130 },
  { title: '类型', key: 'javaType', width: 110 },
  { title: '注释', key: 'comment', ellipsis: true },
  {
    title: '主键',
    key: 'primaryKey',
    width: 70,
    align: 'center',
    render: (row: CodeColumn) => (row.primaryKey ? '✓' : ''),
  },
  {
    title: '可空',
    key: 'nullable',
    width: 70,
    align: 'center',
    render: (row: CodeColumn) => (row.nullable ? '是' : '否'),
  },
  {
    title: '审计',
    key: 'auditField',
    width: 70,
    align: 'center',
    render: (row: CodeColumn) => (row.auditField ? '✓' : ''),
  },
]);

const resultColumns = computed<DataTableColumns<GeneratedFile>>(() => [
  { title: '文件路径', key: 'relativePath', ellipsis: true },
  { title: '类型', key: 'type', width: 90, align: 'center' },
  {
    title: '状态',
    key: 'skipped',
    width: 100,
    align: 'center',
    render: (row: GeneratedFile) => (row.skipped ? '已跳过' : '已生成'),
  },
]);

// 行点击选中（左栏表清单）
function tableRowProps(row: CodeTable) {
  return {
    style: 'cursor: pointer;',
    onClick: () => selectTable(row),
  };
}

function tableRowClassName(row: CodeTable): string {
  return row.tableName === selectedTable.value ? 'row-selected' : '';
}

// setup 顶层直接加载（对齐 KeepAlive 约定，避免 onMounted 时机问题）
loadTables();
</script>

<template>
  <div class="p-4">
    <n-space vertical :size="16">
      <div class="flex flex-wrap gap-4">
        <!-- 左：数据表清单 -->
        <n-card title="数据表" class="min-w-[360px] flex-1" :bordered="false">
          <template #header-extra>
            <n-button v-access="'codegen:list'" text size="small" @click="loadTables">
              刷新
            </n-button>
          </template>
          <n-data-table
            :columns="tableColumns"
            :data="tables"
            :loading="loadingTables"
            :row-key="(row: CodeTable) => row.tableName"
            :row-props="tableRowProps"
            :row-class-name="tableRowClassName"
            :bordered="false"
            size="small"
            :max-height="520"
          />
        </n-card>

        <!-- 右：字段 + 选项 + 结果 -->
        <div class="flex min-w-[420px] flex-1 flex-col gap-4">
          <n-card title="字段信息" :bordered="false">
            <n-data-table
              v-if="selectedTable"
              :columns="columnColumns"
              :data="columns"
              :loading="loadingColumns"
              :row-key="(row: CodeColumn) => row.columnName"
              :bordered="false"
              size="small"
              :max-height="260"
            />
            <n-empty v-else description="请选择左侧的数据表" />
          </n-card>

          <n-card title="生成选项" :bordered="false">
            <n-form :model="options" label-placement="left" :label-width="96">
              <n-space vertical :size="12">
                <div class="flex flex-wrap gap-4">
                  <n-form-item label="模块名" class="flex-1" label-placement="left">
                    <n-input
                      v-model:value="options.moduleName"
                      placeholder="默认：{菜单名}管理"
                    />
                  </n-form-item>
                  <n-form-item label="菜单名" class="flex-1" label-placement="left">
                    <n-input
                      v-model:value="options.menuName"
                      placeholder="默认：表注释"
                    />
                  </n-form-item>
                </div>
                <div class="flex flex-wrap gap-4">
                  <n-form-item label="模块图标" class="flex-1" label-placement="left">
                    <n-input v-model:value="options.moduleIcon" />
                  </n-form-item>
                  <n-form-item label="模块排序" label-placement="left">
                    <n-input-number
                      v-model:value="options.moduleSort"
                      :min="0"
                      style="width: 100%"
                    />
                  </n-form-item>
                  <n-form-item label="菜单排序" label-placement="left">
                    <n-input-number
                      v-model:value="options.menuSort"
                      :min="0"
                      style="width: 100%"
                    />
                  </n-form-item>
                </div>
                <n-form-item label="生成范围" label-placement="left">
                  <n-space>
                    <n-checkbox v-model:checked="options.genBackend">后端 Java</n-checkbox>
                    <n-checkbox v-model:checked="options.genFrontend">前端 Vue</n-checkbox>
                    <n-checkbox v-model:checked="options.genSql">权限 SQL</n-checkbox>
                  </n-space>
                </n-form-item>
                <n-form-item label="覆盖已存在" label-placement="left">
                  <n-checkbox v-model:checked="options.overwrite" />
                </n-form-item>
                <n-space justify="end">
                  <n-button
                    v-access="'codegen:generate'"
                    type="primary"
                    :loading="generating"
                    :disabled="!selectedTable"
                    @click="handleGenerate"
                  >
                    生成
                  </n-button>
                </n-space>
              </n-space>
            </n-form>
          </n-card>

          <n-card v-if="results.length" title="生成结果" :bordered="false">
            <n-data-table
              :columns="resultColumns"
              :data="results"
              :row-key="(row: GeneratedFile) => row.relativePath"
              :bordered="false"
              size="small"
            />
          </n-card>
        </div>
      </div>
    </n-space>
  </div>
</template>

<style scoped>
:deep(.row-selected) > td {
  background-color: rgba(24, 160, 88, 0.12);
}
</style>
