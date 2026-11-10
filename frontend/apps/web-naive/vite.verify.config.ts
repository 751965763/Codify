import { defineConfig } from '@vben/vite-config';

// 临时验证配置：仅覆盖构建输出目录到 build-verify，旁路 dist 无法删除问题。
export default defineConfig(async () => {
  return {
    application: {},
    vite: {
      build: {
        outDir: 'build-verify',
      },
      server: {
        proxy: {
          '/api': {
            changeOrigin: true,
            rewrite: (path) => path.replace(/^\/api/, ''),
            target: 'http://localhost:8080/api',
            ws: true,
          },
          '/ws': {
            changeOrigin: true,
            target: 'ws://localhost:8080',
            ws: true,
          },
        },
      },
    },
  };
});
