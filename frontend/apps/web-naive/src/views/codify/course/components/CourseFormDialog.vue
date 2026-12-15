<script setup lang="ts">
/**
 * 新建 / 编辑课程弹窗（「我的课程」与「课程管理」共用同一实现，避免两处各写一份）。
 * 布局：左侧课程封面（预览 + 预设三选一 + 上传），右侧课程信息两列排布。
 */
defineOptions({ name: 'CourseFormDialog' });

import { computed, reactive, ref, watch } from 'vue';

import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NSelect,
  NSpace,
  useMessage,
} from 'naive-ui';

import { requestClient } from '#/api/request';
import type { CourseApi } from '#/api/codify/course';

const props = withDefaults(
  defineProps<{
    /** 弹窗显示状态（v-model:show） */
    show: boolean;
    /** 传入课程即为编辑模式；null 为新建 */
    course?: CourseApi.CourseDTO | null;
    /** 外部提交中（按钮 loading） */
    submitting?: boolean;
  }>(),
  { course: null, submitting: false },
);

const emit = defineEmits<{
  (e: 'update:show', value: boolean): void;
  (e: 'submit', payload: CourseApi.CourseFormPayload): void;
}>();

const message = useMessage();

const isEdit = computed(() => !!props.course);

const TEMPLATE_OPTIONS = [
  { label: 'Vue 3（CDN 模板）', value: 'VUE' },
  { label: 'jQuery（CDN 模板）', value: 'JQUERY' },
  { label: '空白项目', value: 'EMPTY' },
];

const IDE_MODE_OPTIONS = [
  { label: '内置编辑器（Monaco，轻量）', value: 'MONACO' },
  { label: '容器化 VS Code（code-server，可构建 Vue）', value: 'CODE_SERVER' },
];

/** 预设封面：与「我的课程」卡片的回退封面保持一致 */
const COVER_PRESETS = [
  { label: 'Linux / 云计算', value: '/images/course-cover-linux.webp' },
  { label: '人文 / 历史', value: '/images/course-cover-humanities.webp' },
  { label: 'Web / 编程', value: '/images/course-cover-web.webp' },
];

const form = reactive<CourseApi.CourseFormPayload>({
  code: '',
  cover: '',
  description: '',
  ideMode: 'MONACO',
  name: '',
  term: '',
  templateType: 'VUE',
});

function resetForm() {
  const course = props.course;
  Object.assign(form, {
    code: course?.code ?? '',
    cover: course?.cover ?? '',
    description: course?.description ?? '',
    ideMode: course?.ideMode ?? 'MONACO',
    name: course?.name ?? '',
    term: course?.term ?? '',
    templateType: course?.templateType ?? 'VUE',
  });
}

watch(
  () => [props.show, props.course] as const,
  ([show]) => {
    if (show) {
      resetForm();
    }
  },
  { immediate: true },
);

function onShowChange(value: boolean) {
  emit('update:show', value);
}

// ===================== 封面上传 =====================
const fileInput = ref<HTMLInputElement | null>(null);
const uploading = ref(false);

function pickFile() {
  fileInput.value?.click();
}

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) {
    return;
  }
  if (file.size > 10 * 1024 * 1024) {
    message.warning('封面图片不超过 10MB');
    return;
  }
  uploading.value = true;
  try {
    const formData = new FormData();
    formData.append('file', file);
    const res: any = await requestClient.post('/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    const url = res?.url ?? res?.data?.url;
    if (!url) {
      message.error('上传失败：未获取到图片地址');
      return;
    }
    form.cover = url;
    message.success('封面已上传');
  } catch {
    message.error('封面上传失败');
  } finally {
    uploading.value = false;
  }
}

function submit() {
  const name = form.name.trim();
  const code = form.code.trim();
  if (!name) {
    message.warning('请填写课程名称');
    return;
  }
  if (!isEdit.value) {
    if (!code) {
      message.warning('请填写课程编号');
      return;
    }
    if (!/^[A-Za-z0-9-]{2,32}$/.test(code)) {
      message.warning('课程编号仅允许字母/数字/连字符，2-32 位');
      return;
    }
  }
  emit('submit', {
    code,
    cover: form.cover.trim(),
    description: form.description.trim(),
    ideMode: form.ideMode,
    name,
    term: form.term.trim(),
    templateType: form.templateType,
  });
}
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="isEdit ? '编辑课程' : '新建课程'"
    class="w-[780px] max-w-[calc(100vw-32px)]"
    :auto-focus="false"
    @update:show="onShowChange"
  >
    <div class="flex flex-col gap-5 lg:flex-row">
      <!-- 左：课程封面 -->
      <div class="w-full shrink-0 lg:w-[248px]">
        <div class="mb-2 text-xs text-gray-500">课程封面</div>
        <div
          class="aspect-[16/10] w-full overflow-hidden rounded-lg border border-gray-200 bg-gray-50"
        >
          <img
            v-if="form.cover"
            :src="form.cover"
            alt="课程封面预览"
            class="h-full w-full object-cover"
          />
          <div
            v-else
            class="flex h-full items-center justify-center px-3 text-center text-xs text-gray-400"
          >
            未设置，将按课程名称自动匹配预设封面
          </div>
        </div>

        <div class="mt-2 grid grid-cols-3 gap-2">
          <button
            v-for="preset in COVER_PRESETS"
            :key="preset.value"
            type="button"
            class="overflow-hidden rounded border transition"
            :class="
              form.cover === preset.value
                ? 'border-blue-500 ring-2 ring-blue-500'
                : 'border-gray-200 opacity-80 hover:opacity-100'
            "
            :title="preset.label"
            @click="form.cover = preset.value"
          >
            <img
              :src="preset.value"
              :alt="preset.label"
              class="aspect-[16/10] w-full object-cover"
            />
          </button>
        </div>

        <div class="mt-2 flex items-center gap-2">
          <NButton size="small" secondary :loading="uploading" @click="pickFile">
            上传图片
          </NButton>
          <NButton
            size="small"
            quaternary
            :disabled="!form.cover"
            @click="form.cover = ''"
          >
            清除
          </NButton>
        </div>
        <input
          ref="fileInput"
          type="file"
          accept="image/png,image/jpeg,image/gif,image/webp,image/bmp"
          class="hidden"
          @change="onFileChange"
        />
        <div class="mt-2 text-xs leading-5 text-gray-400">
          支持 PNG / JPG / GIF / WebP / BMP，不超过 10MB
        </div>
      </div>

      <!-- 右：课程信息 -->
      <NForm label-placement="top" class="min-w-0 flex-1">
        <div class="grid grid-cols-1 gap-x-4 lg:grid-cols-2">
          <NFormItem label="课程名称" required>
            <NInput v-model:value="form.name" placeholder="如 Web 前端基础" />
          </NFormItem>
          <NFormItem label="课程编号" required>
            <NInput
              v-model:value="form.code"
              :disabled="isEdit"
              placeholder="如 C-2026-001（字母/数字/连字符）"
            />
          </NFormItem>
          <NFormItem label="学期">
            <NInput v-model:value="form.term" placeholder="如 2026春" />
          </NFormItem>
          <NFormItem label="课程模板">
            <NSelect
              v-model:value="form.templateType"
              :options="TEMPLATE_OPTIONS"
            />
          </NFormItem>
          <NFormItem label="IDE 模式" class="lg:col-span-2">
            <NSelect v-model:value="form.ideMode" :options="IDE_MODE_OPTIONS" />
          </NFormItem>
          <NFormItem label="课程简介" class="lg:col-span-2">
            <NInput
              v-model:value="form.description"
              type="textarea"
              :autosize="{ minRows: 3, maxRows: 5 }"
              placeholder="介绍课程目标、适用对象或实训方向"
            />
          </NFormItem>
        </div>
      </NForm>
    </div>

    <template #footer>
      <NSpace justify="end">
        <NButton @click="onShowChange(false)">取消</NButton>
        <NButton type="primary" :loading="submitting" @click="submit">
          {{ isEdit ? '保存' : '创建课程' }}
        </NButton>
      </NSpace>
    </template>
  </NModal>
</template>
