<script setup lang="ts">
/**
 * 水印管理页。
 *
 * <p>管理系统全局水印配置（单行，存数据库 sys_watermark_config 表）。
 * 保存后通过 CustomEvent 通知 basic.vue 实时刷新水印。
 */
defineOptions({ name: 'SystemWatermarkIndex' });
import { onMounted, reactive, ref } from 'vue';
import { useMessage } from 'naive-ui';
import {
  getWatermarkConfig,
  saveWatermarkConfig,
} from '#/api/system/watermark';
import type { WatermarkConfigUpdateRequest } from '#/api/system/watermark';

const message = useMessage();

const loading = ref(false);
const saving = ref(false);

// ===================== 表单状态 =====================
const form = reactive({
  enabled: true,
  content: 'ShellForge',
  fontColor: 'rgba(0,0,0,0.12)',
  fontSizeNum: 16,
  rows: 2,
  rotate: 30,
  globalAlpha: 0.25,
});

// 文字方向选项
const rotateOptions = [
  { label: '水平 (0°)', value: 0 },
  { label: '对角 (30°)', value: 30 },
  { label: '反向对角 (-30°)', value: -30 },
  { label: '垂直 (90°)', value: 90 },
];

// ===================== 初始化 =====================
onMounted(async () => {
  loading.value = true;
  try {
    const cfg = await getWatermarkConfig();
    form.enabled = cfg.enabled === 1;
    form.content = cfg.content || 'ShellForge';
    form.fontColor = cfg.fontColor || 'rgba(0,0,0,0.12)';
    form.fontSizeNum = parseInt(cfg.fontSize || '16px', 10) || 16;
    form.rows = cfg.rows ?? 2;
    form.rotate = cfg.rotate ?? 30;
    form.globalAlpha = cfg.globalAlpha ?? 0.25;
  } catch {
    // 无配置时不报错
  } finally {
    loading.value = false;
  }
});

// ===================== 保存 =====================
async function handleSave() {
  saving.value = true;
  try {
    const payload: WatermarkConfigUpdateRequest = {
      enabled: form.enabled ? 1 : 0,
      content: form.content,
      fontColor: form.fontColor,
      fontSize: `${form.fontSizeNum}px`,
      rows: form.rows,
      rotate: form.rotate,
      globalAlpha: form.globalAlpha,
    };
    await saveWatermarkConfig(payload);
    message.success('水印配置已保存');
    // 通知 basic.vue 刷新水印
    window.dispatchEvent(new CustomEvent('shellforge:watermark-updated'));
  } catch {
    // 拦截器已统一提示
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <div class="p-4">
    <n-spin :show="loading">
      <n-card title="水印配置" class="max-w-2xl">
        <n-form :model="form" label-placement="left" label-width="100px">
          <!-- 启用状态 -->
          <n-form-item label="启用状态" path="enabled">
            <n-switch v-model:value="form.enabled">
              <template #checked>启用</template>
              <template #unchecked>禁用</template>
            </n-switch>
          </n-form-item>

          <!-- 水印内容 -->
          <n-form-item label="水印内容" path="content">
            <n-input
              v-model:value="form.content"
              placeholder="如：ShellForge 机密"
              style="max-width: 320px"
            />
          </n-form-item>

          <!-- 文字颜色 -->
          <n-form-item label="文字颜色" path="fontColor">
            <n-color-picker
              v-model:value="form.fontColor"
              :modes="['rgba']"
              :show-alpha="true"
              style="max-width: 320px"
            />
          </n-form-item>

          <!-- 字号 -->
          <n-form-item label="字号" path="fontSizeNum">
            <n-input-number
              v-model:value="form.fontSizeNum"
              :min="8"
              :max="72"
              :step="1"
              style="max-width: 200px"
            >
              <template #suffix>px</template>
            </n-input-number>
          </n-form-item>

          <!-- 行数 -->
          <n-form-item label="行数" path="rows">
            <n-input-number
              v-model:value="form.rows"
              :min="1"
              :max="10"
              :step="1"
              style="max-width: 200px"
            />
          </n-form-item>

          <!-- 文字方向 -->
          <n-form-item label="文字方向" path="rotate">
            <n-select
              v-model:value="form.rotate"
              :options="rotateOptions"
              style="max-width: 240px"
            />
          </n-form-item>

          <!-- 不透明度 -->
          <n-form-item label="不透明度" path="globalAlpha">
            <n-slider
              v-model:value="form.globalAlpha"
              :min="0"
              :max="1"
              :step="0.05"
              :marks="{ 0: '0', 0.25: '0.25', 0.5: '0.5', 0.75: '0.75', 1: '1' }"
              style="max-width: 320px"
            />
          </n-form-item>

          <!-- 保存按钮 -->
          <n-form-item label=" ">
            <n-button
              v-access="'watermark:update'"
              type="primary"
              :loading="saving"
              @click="handleSave"
            >
              保存配置
            </n-button>
          </n-form-item>
        </n-form>
      </n-card>
    </n-spin>
  </div>
</template>
