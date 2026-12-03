<script lang="ts" setup>
import { computed } from 'vue';

import { AuthPageLayout } from '@vben/layouts';
import { preferences } from '@vben/preferences';

import { $t } from '#/locales';

import CodeEditorAnimation from './code-editor-animation.vue';

const appName = computed(() => preferences.app.name);
const logo = computed(() => preferences.logo.source);
const logoDark = computed(() => preferences.logo.sourceDark);
</script>

<template>
  <AuthPageLayout
    :app-name="appName"
    :logo="logo"
    :logo-dark="logoDark"
    :page-description="$t('authentication.pageDesc')"
    :page-title="$t('authentication.pageTitle')"
    slogan-image="/images/login-illustration.jpg"
  >
    <!-- 顶部 Codify 标识：桌面叠在左品牌区之上，移动端叠在 banner 之上 -->
    <template #logo>
      <div class="codify-logo" aria-label="Codify">
        <span class="codify-logo__mark" aria-hidden="true">
          <img src="/favicon.svg" alt="" width="34" height="34" />
        </span>
        <span class="codify-logo__wordmark">Codify</span>
      </div>
    </template>

    <!-- 桌面左品牌叙事区（lg+） -->
    <template #brand>
      <div class="codify-brand">
        <img
          class="codify-brand__photo"
          src="/images/login-illustration.jpg"
          alt=""
          aria-hidden="true"
        />
        <div class="codify-brand__veil" aria-hidden="true"></div>

        <div class="codify-brand__body">
          <p class="codify-brand__eyebrow">编程学习 · 上机考试 · 教学洞察</p>
          <h1 class="codify-brand__title">Codify</h1>
          <p class="codify-brand__tagline">写代码，见真章</p>

          <!-- HTML 编辑器动画主视觉：打字机逐行显现 + 光标闪烁 + 轻微浮动 -->
          <CodeEditorAnimation class="codify-brand__editor" />

          <ul class="codify-brand__values">
            <li>
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <path
                  d="M4 5.5A2.5 2.5 0 0 1 6.5 3H20v16H6.5A2.5 2.5 0 0 0 4 21z"
                />
                <path d="M4 18.5A2.5 2.5 0 0 1 6.5 16H20" />
              </svg>
              <span>编程学习<small>章节化学习路径，边学边练</small></span>
            </li>
            <li>
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <rect x="3" y="4" width="18" height="16" rx="2" />
                <path d="M7 9l3 3-3 3M13 15h4" />
              </svg>
              <span>上机考试<small>真实代码环境，提交即出结果</small></span>
            </li>
            <li>
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <path d="M4 20V10M10 20V4M16 20v-7M22 20H2" />
              </svg>
              <span>班级洞察<small>通过率、活跃度与进度一目了然</small></span>
            </li>
          </ul>
        </div>

        <div class="codify-brand__bottom">
          面向编程教育的一体化实践平台 · 让每一次提交都有迹可循
        </div>
      </div>
    </template>

    <!-- 移动端顶部品牌 banner（<lg） -->
    <template #auth-banner>
      <div class="codify-banner">
        <img
          class="codify-banner__photo"
          src="/images/login-illustration.jpg"
          alt=""
          aria-hidden="true"
        />
        <div class="codify-banner__veil" aria-hidden="true"></div>
        <div class="codify-banner__tagline">写代码，见真章</div>
      </div>
    </template>
  </AuthPageLayout>
</template>

<style scoped>
/* 运行时未注入 --brand-cyan，此处按 design-tokens.md 第 13 节令牌局部注入 */
.codify-brand,
.codify-banner {
  --brand-cyan: 192 91% 40%;
}

/* ---------- 顶部标识（桌面 / 移动端共用） ---------- */
.codify-logo {
  position: absolute;
  top: 24px;
  left: 24px;
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 8px;
  color: hsl(var(--primary-foreground));
  pointer-events: none;
}
.codify-logo__mark {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  flex: none;
}
.codify-logo__mark img {
  display: block;
  width: 100%;
  height: 100%;
}
.codify-logo__wordmark {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.01em;
}

/* ---------- 桌面左品牌叙事区 ---------- */
.codify-brand {
  position: absolute;
  inset: 0;
  isolation: isolate;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 48px;
  background: hsl(var(--primary));
  color: hsl(var(--primary-foreground));
}
.codify-brand__photo {
  position: absolute;
  inset: 0;
  z-index: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}
.codify-brand__veil {
  position: absolute;
  inset: 0;
  z-index: 1;
  background: linear-gradient(
    135deg,
    hsl(var(--primary) / 0.92),
    hsl(var(--brand-cyan) / 0.88)
  );
  pointer-events: none;
}
.codify-brand__body,
.codify-brand__bottom {
  position: relative;
  z-index: 2;
}
.codify-brand__body {
  max-width: 520px;
  margin: auto 0;
  padding: 32px 0;
}
.codify-brand__eyebrow {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: hsl(var(--primary-foreground) / 0.75);
  margin: 0 0 16px;
}
.codify-brand__title {
  font-size: 40px;
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: -0.03em;
  margin: 0 0 12px;
}
.codify-brand__tagline {
  font-size: 22px;
  font-weight: 500;
  line-height: 1.4;
  color: hsl(var(--primary-foreground) / 0.94);
  margin: 0 0 28px;
}

/* ---------- HTML 编辑器动画主视觉（组件包装） ---------- */
.codify-brand__editor {
  position: relative;
  z-index: 2;
  max-width: 470px;
  margin: 0 0 28px;
}

.codify-brand__values {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 16px;
}
.codify-brand__values li {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
  color: hsl(var(--primary-foreground) / 0.85);
}
.codify-brand__values svg {
  flex: none;
  opacity: 0.9;
}
.codify-brand__values small {
  display: block;
  font-size: 12px;
  color: hsl(var(--primary-foreground) / 0.65);
  margin-top: 1px;
}
.codify-brand__bottom {
  font-size: 12px;
  color: hsl(var(--primary-foreground) / 0.65);
  border-top: 1px solid hsl(var(--primary-foreground) / 0.2);
  padding-top: 16px;
}

/* ---------- 移动端顶部 banner ---------- */
.codify-banner {
  display: none;
}
@media (max-width: 1023px) {
  .codify-brand {
    padding: 32px;
  }
  .codify-brand__title {
    font-size: 34px;
  }
}
@media (max-width: 639px) {
  .codify-logo {
    top: 20px;
    left: 20px;
  }
  .codify-logo__mark {
    width: 28px;
    height: 28px;
  }
  .codify-logo__wordmark {
    font-size: 15px;
  }
  .codify-banner {
    position: fixed;
    top: 0;
    left: 0;
    display: block;
    width: 100%;
    height: 160px;
    z-index: 10;
    overflow: hidden;
    isolation: isolate;
    pointer-events: none;
    background: hsl(var(--primary));
    color: hsl(var(--primary-foreground));
  }
  .codify-banner__photo {
    position: absolute;
    inset: 0;
    z-index: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
    object-position: center;
  }
  .codify-banner__veil {
    position: absolute;
    inset: 0;
    z-index: 1;
    background: linear-gradient(
      135deg,
      hsl(var(--primary) / 0.92),
      hsl(var(--brand-cyan) / 0.88)
    );
  }
  .codify-banner__tagline {
    position: absolute;
    right: 20px;
    bottom: 20px;
    left: 20px;
    z-index: 2;
    font-size: 18px;
    font-weight: 600;
  }
  /* 表单下移避让顶部 banner */
  :deep(html body .min-h-full[data-side='right']),
  :deep(html body .min-h-full[data-side='bottom']) {
    padding-top: 160px;
  }
}
</style>
