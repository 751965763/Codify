// 临时验证脚本：绕过 vite 8.1.5 在沙箱中损坏的 CLI(CAC) 子命令解析，
// 直接调用 Vite 的编程式 build() API，并把产物输出到「每次运行都全新的」目录
// （旁路 dist / build-verify 在沙箱无法删除的问题：vite 的 prepareOutDir 在
//  输出目录已存在时会调用 safe-delete 的 trash 操作，沙箱内该操作失败抛错，
//  故这里用时间戳生成尚未存在的目录，使其跳过 emptying 步骤）。验证后删除本文件。
import { build } from 'vite';
import { resolve } from 'node:path';

const root = process.cwd();
const outDir = `build-verify-${Date.now()}`;

try {
  await build({
    root,
    configFile: resolve(root, 'vite.config.ts'),
    mode: 'production',
    build: {
      outDir,
      emptyOutDir: true,
    },
  });
  console.log('BUILD_SUCCESS');
  process.exit(0);
} catch (err) {
  console.error('BUILD_FAILED');
  console.error(err);
  process.exit(1);
}
