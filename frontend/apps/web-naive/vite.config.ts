import { defineConfig } from '@vben/vite-config';

export default defineConfig(async () => {
  return {
    application: {},
    vite: {
      server: {
        proxy: {
          '/api': {
            changeOrigin: true,
            rewrite: (path) => path.replace(/^\/api/, ''),
            // mock代理目标地址
            target: 'http://localhost:8080/api',
            ws: true,
          },
          // 上传的图片等静态资源：后端将 /uploads/** 映射到磁盘 target/upload/
          // 开发环境需代理到后端，否则 /uploads/xxx 会落到 Vite 自身返回 HTML 导致破图
          '/uploads': {
            changeOrigin: true,
            target: 'http://localhost:8080',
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
