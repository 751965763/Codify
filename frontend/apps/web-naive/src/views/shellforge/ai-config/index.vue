<script setup lang="ts">
defineOptions({ name: 'SystemAiconfig' });
import { onMounted, ref } from 'vue';
import { useMessage } from 'naive-ui';
import { aiConfigApi, type AiConfigVO } from '#/api/shellforge/ai-config';

const message = useMessage();

// ===================== 表单数据 =====================
const loading = ref(false);
const saving = ref(false);
const testing = ref(false);
const testResult = ref<{ success: boolean; message: string } | null>(null);

const form = ref({
  provider: '',
  baseUrl: '',
  apiKey: '',
  modelName: '',
  timeoutSeconds: 60,
});

const providerPresets: Record<string, string> = {
  openai: 'https://api.openai.com',
  hunyuan: 'https://hunyuan.tencentcloudapi.com',
  ollama: 'http://localhost:11434/v1',
  custom: '',
};

// ===================== 初始化 =====================
onMounted(async () => {
  loading.value = true;
  try {
    const config: AiConfigVO = await aiConfigApi.get();
    if (config) {
      form.value.provider = config.provider || '';
      form.value.baseUrl = config.baseUrl || '';
      form.value.apiKey = config.apiKeyMasked || ''; // 回显脱敏值
      form.value.modelName = config.modelName || '';
    }
  } catch {
    // 无配置时不报错
  } finally {
    loading.value = false;
  }
});

// ===================== Provider 切换 =====================
function onProviderChange(value: string) {
  if (value && providerPresets[value]) {
    form.value.baseUrl = providerPresets[value];
  }
}

// ===================== 测试连接 =====================
async function handleTest() {
  if (!form.value.baseUrl) {
    message.warning('请输入 Base URL');
    return;
  }
  if (!form.value.apiKey || form.value.apiKey.match(/^\*+$/)) {
    message.warning('请填写 API Key');
    return;
  }

  testing.value = true;
  testResult.value = null;
  try {
    const result = await aiConfigApi.test({
      provider: form.value.provider,
      baseUrl: form.value.baseUrl,
      apiKey: form.value.apiKey,
      modelName: form.value.modelName || 'gpt-3.5-turbo',
    });
    testResult.value = result;
  } catch {
    testResult.value = { success: false, message: '测试请求失败' };
  } finally {
    testing.value = false;
  }
}

// ===================== 保存 =====================
async function handleSave() {
  if (!form.value.provider) {
    message.warning('请选择大模型提供商');
    return;
  }
  if (!form.value.baseUrl) {
    message.warning('请输入 Base URL');
    return;
  }
  if (!form.value.modelName) {
    message.warning('请输入模型名称');
    return;
  }

  saving.value = true;
  try {
    await aiConfigApi.save({
      provider: form.value.provider,
      baseUrl: form.value.baseUrl,
      apiKey: form.value.apiKey || '',
      modelName: form.value.modelName,
    });
    message.success('AI 配置已保存');
    testResult.value = null;

    // 重新加载配置以回显脱敏 Key
    const config: AiConfigVO = await aiConfigApi.get();
    if (config) {
      form.value.apiKey = config.apiKeyMasked || '';
    }
  } catch {
    // 拦截器统一处理
  } finally {
    saving.value = false;
  }
}

// ===================== 获取 provider 显示标签 =====================
function getProviderLabel(value: string): string {
  const labels: Record<string, string> = {
    openai: 'OpenAI',
    hunyuan: '腾讯云混元',
    ollama: 'Ollama（本地）',
    custom: '自定义',
  };
  return labels[value] || value || '未知';
}
</script>

<template>
  <div class="p-4">
    <div class="mb-4 flex items-center justify-between">
      <h2 class="text-lg font-medium">AI 配置</h2>
    </div>

    <n-spin :show="loading">
      <n-card title="大模型 API 配置" class="max-w-[640px]">
        <n-form :model="form" label-placement="top" class="max-w-[480px]">
          <!-- Provider -->
          <n-form-item label="大模型提供商">
            <n-select
              v-model:value="form.provider"
              :options="[
                { label: 'OpenAI', value: 'openai' },
                { label: '腾讯云混元', value: 'hunyuan' },
                { label: 'Ollama（本地部署）', value: 'ollama' },
                { label: '自定义', value: 'custom' },
              ]"
              placeholder="请选择大模型提供商"
              @update:value="onProviderChange"
            />
          </n-form-item>

          <!-- Base URL -->
          <n-form-item label="API Base URL">
            <div class="w-full">
              <n-input
                v-model:value="form.baseUrl"
                placeholder="如 https://api.openai.com"
              />
              <div class="mt-1 text-xs text-gray-400">
                支持 OpenAI 兼容 API 的端点地址
              </div>
            </div>
          </n-form-item>

          <!-- API Key -->
          <n-form-item label="API Key">
            <div class="w-full">
              <n-input type="password"
                v-model:value="form.apiKey"
                placeholder="留空则不修改"
                autocomplete="new-password"
              />
              <div class="mt-1 text-xs text-gray-400">
                留空则不修改已有 Key；编辑时输入新 Key 替换
              </div>
            </div>
          </n-form-item>

          <!-- Model Name -->
          <n-form-item label="模型名称">
            <n-input
              v-model:value="form.modelName"
              placeholder="如 gpt-4o / hunyuan-pro / llama3:8b"
            />
          </n-form-item>

          <!-- 超时时间 -->
          <n-form-item label="超时时间（秒）">
            <div class="w-full">
              <n-input-number
                v-model:value="form.timeoutSeconds"
                :min="10"
                :max="300"
                style="width: 100%"
              />
              <div class="mt-1 text-xs text-gray-400">
                API请求超时秒数，范围 10-300，默认 60
              </div>
            </div>
          </n-form-item>

          <!-- 操作按钮 -->
          <n-form-item>
            <n-space>
              <n-button
                v-access="'ai:config'"
                :loading="testing"
                @click="handleTest"
              >
                测试连接
              </n-button>
              <n-button
                v-access="'ai:config:save'"
                type="primary"
                :loading="saving"
                @click="handleSave"
              >
                保存配置
              </n-button>
            </n-space>
          </n-form-item>
        </n-form>

        <!-- 测试结果 -->
        <n-alert
          v-if="testResult"
          :type="testResult.success ? 'success' : 'error'"
          :title="testResult.success ? '连接成功' : '连接失败'"
          show-icon
          class="mt-4"
          closable
          @close="testResult = null"
        >
          {{ testResult.message }}
        </n-alert>

        <!-- 当前配置摘要 -->
        <n-descriptions
          v-if="form.provider"
          title="当前配置"
          :column="1"
          bordered
          size="small"
          class="mt-4"
        >
          <n-descriptions-item label="提供商">
            {{ getProviderLabel(form.provider) }}
          </n-descriptions-item>
          <n-descriptions-item label="Base URL">
            {{ form.baseUrl || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="API Key">
            {{ form.apiKey || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="模型">
            {{ form.modelName || '—' }}
          </n-descriptions-item>
        </n-descriptions>
      </n-card>
    </n-spin>
  </div>
</template>
