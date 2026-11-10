<script setup lang="ts">
defineOptions({ name: 'TerminalSettings' });
import { computed, reactive, watch } from 'vue';
import { useMessage } from 'naive-ui';
import { RefreshIcon } from '../icons';
import { useTerminalSettingsStore } from '#/store/terminal-settings';

const message = useMessage();
const settings = useTerminalSettingsStore();

/** 草稿状态：用户在抽屉中编辑的值，点击「确定」前不会影响终端 */
const draft = reactive({
  background: settings.background,
  opacity: settings.opacity,
  fontFamily: settings.fontFamily,
  fontSize: settings.fontSize,
});

/** 当抽屉重新打开时，同步当前生效的设置到草稿 */
watch(
  () => settings.background,
  (v) => (draft.background = v),
);
watch(
  () => settings.opacity,
  (v) => (draft.opacity = v),
);
watch(
  () => settings.fontFamily,
  (v) => (draft.fontFamily = v),
);
watch(
  () => settings.fontSize,
  (v) => (draft.fontSize = v),
);

/** 透明度百分比文本 */
const opacityPercent = computed(() => `${draft.opacity}%`);

/** 预览框样式：实时反映草稿的背景色 + 透明度 + 字号 + 字体 */
const previewStyle = computed(() => {
  const hex = draft.background.trim().replace(/^#/, '');
  const full =
    hex.length === 3
      ? hex
          .split('')
          .map((c) => c + c)
          .join('')
      : hex;
  let bg = draft.background;
  if (full.length === 6 && draft.opacity < 100) {
    const r = parseInt(full.slice(0, 2), 16);
    const g = parseInt(full.slice(2, 4), 16);
    const b = parseInt(full.slice(4, 6), 16);
    const a = Math.max(0, Math.min(1, draft.opacity / 100));
    bg = `rgba(${r}, ${g}, ${b}, ${Number(a.toFixed(2))})`;
  }
  return {
    background: bg,
    fontSize: `${draft.fontSize}px`,
    fontFamily: draft.fontFamily,
  };
});

/** 预览文字颜色：依据背景明暗自动取黑/白，保证可读 */
const previewColor = computed(() => {
  const hex = draft.background.trim().replace(/^#/, '');
  const full =
    hex.length === 3
      ? hex
          .split('')
          .map((c) => c + c)
          .join('')
      : hex;
  if (full.length !== 6) {
    return '#e5e7eb';
  }
  const r = parseInt(full.slice(0, 2), 16);
  const g = parseInt(full.slice(2, 4), 16);
  const b = parseInt(full.slice(4, 6), 16);
  const a = Math.max(0, Math.min(1, draft.opacity / 100));
  const blend = (c: number) => Math.round(c * a + 255 * (1 - a));
  const rr = blend(r);
  const gg = blend(g);
  const bb = blend(b);
  const luminance = (rr * 299 + gg * 587 + bb * 114) / 1000;
  return luminance > 150 ? '#111827' : '#e5e7eb';
});

/** 确定按钮：将草稿写入 store，触发终端实时更新 */
function handleApply() {
  settings.applySettings({
    background: draft.background,
    opacity: draft.opacity,
    fontFamily: draft.fontFamily,
    fontSize: draft.fontSize,
  });
  message.success('终端设置已应用');
}

/** 恢复默认：先重置草稿，再写入 store */
function handleReset() {
  draft.background = '#1e1e1e';
  draft.opacity = 100;
  draft.fontFamily =
    "'Cascadia Code', 'Fira Code', Consolas, 'Courier New', monospace";
  draft.fontSize = 14;
}
</script>

<template>
  <div class="h-full overflow-auto p-4">
    <n-card
      title="终端外观设置"
      :bordered="false"
      class="max-w-3xl"
      :content-style="{ background: '#2d2d2d', color: '#e5e7eb' }"
      :header-style="{ background: '#2d2d2d', color: '#f3f4f6', borderBottom: '1px solid rgba(128,128,128,0.2)' }"
    >
      <n-form label-placement="top" class="mt-2">
        <!-- 背景色 -->
        <n-form-item label="背景色">
          <div class="w-full">
            <div class="flex items-center gap-3">
              <input
                v-model="draft.background"
                type="color"
                class="h-8 w-14 cursor-pointer rounded border border-gray-300"
                aria-label="选择背景色"
              />
              <n-input
                v-model:value="draft.background"
                placeholder="#1e1e1e"
                style="width: 180px"
              />
            </div>
            <div class="mt-1 text-xs text-gray-300">
              点击色块选择颜色，右侧可手动填写十六进制色值（如 #1e1e1e）。
            </div>
          </div>
        </n-form-item>

        <!-- 透明度 -->
        <n-form-item label="透明度">
          <div class="w-full">
            <div class="flex items-center gap-3">
              <n-slider
                v-model:value="draft.opacity"
                :min="0"
                :max="100"
                class="flex-1"
              />
              <span class="w-12 text-right text-sm tabular-nums">{{ opacityPercent }}</span>
            </div>
            <div class="mt-1 text-xs text-gray-300">
              0% 完全透明（需终端背景支持透明），100% 完全不透明。
            </div>
          </div>
        </n-form-item>

        <!-- 字体 -->
        <n-form-item label="字体">
          <n-select
            v-model:value="draft.fontFamily"
            :options="settings.fontOptions"
            style="width: 100%"
          />
        </n-form-item>

        <!-- 字体大小 -->
        <n-form-item label="字体大小">
          <n-input-number
            v-model:value="draft.fontSize"
            :min="8"
            :max="32"
            addon-after="px"
            style="width: 160px"
          />
        </n-form-item>

        <!-- 操作按钮 -->
        <n-form-item>
          <div class="flex gap-2">
            <n-button type="primary" @click="handleApply">
              确定
            </n-button>
            <n-button @click="handleReset">
              <template #icon><n-icon><RefreshIcon /></n-icon></template>
              恢复默认
            </n-button>
          </div>
        </n-form-item>
      </n-form>

      <!-- 实时预览 -->
      <n-divider orientation="left">预览</n-divider>
      <div
        class="overflow-hidden rounded border p-3"
        :style="{ ...previewStyle, color: previewColor }"
      >
        <div style="opacity: 0.9">user@shellforge:~$</div>
        <div>ls -la</div>
        <div style="opacity: 0.75">点击「确定」后终端将应用以上设置</div>
        <div style="opacity: 0.6">$ echo "Hello ShellForge"</div>
      </div>
      <div class="mt-2 text-xs text-gray-300">
        提示：修改设置后点击「确定」按钮，背景色、字体与字号将在已打开的终端中生效。
      </div>
    </n-card>
  </div>
</template>

<style scoped>
/* 让原生 color input 在 naive 样式下更紧凑 */
:deep(input[type='color']) {
  padding: 2px;
  cursor: pointer;
}
</style>
