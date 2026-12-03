<script lang="ts" setup>
/**
 * 登录页 HTML 编辑器动画主视觉
 * - 打字机逐行显现 + 光标闪烁 + 轻微浮动
 * - 尊重 prefers-reduced-motion（关闭动画时内容直接可见）
 * - 纯装饰，aria-hidden，不参与表单交互
 */
defineOptions({ name: 'CodeEditorAnimation' });
</script>

<template>
  <div class="code-editor-anim" aria-hidden="true">
    <div class="code-editor-anim__bar">
      <span class="code-editor-anim__dot code-editor-anim__dot--red"></span>
      <span class="code-editor-anim__dot code-editor-anim__dot--yellow"></span>
      <span class="code-editor-anim__dot code-editor-anim__dot--green"></span>
      <span class="code-editor-anim__file">index.html</span>
      <span class="code-editor-anim__badge">HTML</span>
    </div>
    <div class="code-editor-anim__body">
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">1</span><code><span class="tok-punc">&lt;!</span><span class="tok-tag">DOCTYPE</span> <span class="tok-attr">html</span><span class="tok-punc">&gt;</span></code>
      </div>
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">2</span><code><span class="tok-punc">&lt;</span><span class="tok-tag">html</span> <span class="tok-attr">lang</span><span class="tok-punc">=</span><span class="tok-str">"zh-CN"</span><span class="tok-punc">&gt;</span></code>
      </div>
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">3</span><code><span class="tok-punc">&lt;</span><span class="tok-tag">head</span><span class="tok-punc">&gt;&lt;</span><span class="tok-tag">title</span><span class="tok-punc">&gt;</span><span class="tok-text">Codify</span><span class="tok-punc">&lt;/</span><span class="tok-tag">title</span><span class="tok-punc">&gt;&lt;/</span><span class="tok-tag">head</span><span class="tok-punc">&gt;</span></code>
      </div>
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">4</span><code><span class="tok-punc">&lt;</span><span class="tok-tag">body</span><span class="tok-punc">&gt;</span></code>
      </div>
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">5</span><code><span class="tok-punc">&lt;</span><span class="tok-tag">h1</span><span class="tok-punc">&gt;</span><span class="tok-text">写代码，见真章</span><span class="tok-punc">&lt;/</span><span class="tok-tag">h1</span><span class="tok-punc">&gt;</span></code>
      </div>
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">6</span><code><span class="tok-punc">&lt;/</span><span class="tok-tag">body</span><span class="tok-punc">&gt;</span></code>
      </div>
      <div class="code-editor-anim__line">
        <span class="code-editor-anim__num">7</span><code><span class="tok-punc">&lt;/</span><span class="tok-tag">html</span><span class="tok-punc">&gt;</span></code><span class="code-editor-anim__cursor"></span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.code-editor-anim {
  --brand-cyan: 192 91% 40%;
  width: 100%;
  overflow: hidden;
  border: 1px solid hsl(0 0% 100% / 0.18);
  border-radius: 12px;
  background: hsl(222 47% 11% / 0.86);
  box-shadow: 0 18px 44px hsl(222 47% 6% / 0.3);
  backdrop-filter: blur(6px);
  animation: cea-float 7s ease-in-out infinite;
}
.code-editor-anim__bar {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 13px;
  background: hsl(222 47% 15% / 0.92);
  border-bottom: 1px solid hsl(0 0% 100% / 0.08);
}
.code-editor-anim__dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex: none;
}
.code-editor-anim__dot--red { background: #ff5f57; }
.code-editor-anim__dot--yellow { background: #febc2e; }
.code-editor-anim__dot--green { background: #28c840; }
.code-editor-anim__file {
  margin-left: 8px;
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 11px;
  color: hsl(210 20% 78%);
}
.code-editor-anim__badge {
  margin-left: auto;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.08em;
  color: hsl(var(--brand-cyan));
  background: hsl(var(--brand-cyan) / 0.16);
  border: 1px solid hsl(var(--brand-cyan) / 0.4);
  border-radius: 4px;
  padding: 2px 6px;
}
.code-editor-anim__body {
  padding: 12px 14px 14px;
  font-family: ui-monospace, SFMono-Regular, Consolas, "Liberation Mono", monospace;
  font-size: 12px;
  line-height: 1.85;
}
.code-editor-anim__line {
  display: flex;
  white-space: pre;
  opacity: 0;
  animation: cea-line-in 0.01ms linear forwards;
}
.code-editor-anim__line code {
  display: block;
  overflow: hidden;
  white-space: nowrap;
  width: 0;
  max-width: calc(100% - 24px);
  animation: cea-line-type 480ms steps(48, end) forwards;
}
.code-editor-anim__num {
  flex: none;
  width: 24px;
  text-align: right;
  padding-right: 11px;
  color: hsl(215 16% 47%);
  user-select: none;
}
.code-editor-anim__line:nth-child(1) { animation-delay: 0.25s; }
.code-editor-anim__line:nth-child(1) code { animation-delay: 0.25s; }
.code-editor-anim__line:nth-child(2) { animation-delay: 0.72s; }
.code-editor-anim__line:nth-child(2) code { animation-delay: 0.72s; }
.code-editor-anim__line:nth-child(3) { animation-delay: 1.19s; }
.code-editor-anim__line:nth-child(3) code { animation-delay: 1.19s; }
.code-editor-anim__line:nth-child(4) { animation-delay: 1.66s; }
.code-editor-anim__line:nth-child(4) code { animation-delay: 1.66s; }
.code-editor-anim__line:nth-child(5) { animation-delay: 2.13s; }
.code-editor-anim__line:nth-child(5) code { animation-delay: 2.13s; }
.code-editor-anim__line:nth-child(6) { animation-delay: 2.6s; }
.code-editor-anim__line:nth-child(6) code { animation-delay: 2.6s; }
.code-editor-anim__line:nth-child(7) { animation-delay: 3.07s; }
.code-editor-anim__line:nth-child(7) code { animation-delay: 3.07s; }

/* 语法高亮：深色代码底上的对比色 */
.code-editor-anim__body .tok-tag { color: #7dd3fc; }
.code-editor-anim__body .tok-attr { color: #fbbf77; }
.code-editor-anim__body .tok-str { color: #86efac; }
.code-editor-anim__body .tok-text { color: #f1f5f9; }
.code-editor-anim__body .tok-punc { color: #94a3b8; }
.code-editor-anim__cursor {
  display: inline-block;
  width: 7px;
  height: 13px;
  margin-left: 3px;
  vertical-align: -2px;
  background: hsl(var(--brand-cyan));
  animation: cea-caret-blink 1.05s steps(1, end) infinite;
}

@keyframes cea-float {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-6px); }
}
@keyframes cea-line-in {
  to { opacity: 1; }
}
@keyframes cea-line-type {
  to { width: 100%; }
}
@keyframes cea-caret-blink {
  0%, 50% { opacity: 1; }
  50.01%, 100% { opacity: 0; }
}

@media (prefers-reduced-motion: reduce) {
  .code-editor-anim,
  .code-editor-anim__cursor {
    animation: none;
  }
  .code-editor-anim__line {
    opacity: 1;
  }
  .code-editor-anim__line code {
    width: 100%;
    animation: none;
  }
}
</style>
