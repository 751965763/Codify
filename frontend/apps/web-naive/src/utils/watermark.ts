/**
 * 系统水印工具：在页面 body 上叠加用户名+昵称+时间的红蓝渐变半透明水印。
 *
 * <p>水印通过 CSS ::after 伪元素生成，pointer-events: none 不影响页面交互，
 * z-index: 9999 保证在所有内容之上。
 *
 * @param username 登录用户名（必填）
 * @param nickname 用户昵称（可选）
 */
export function createWatermark(username: string, nickname?: string) {
  // 移除旧水印（防止重复添加）
  const old = document.getElementById('__shellforge_watermark__');
  if (old) {
    old.remove();
  }

  const text = `${username}${nickname ? ' (' + nickname + ')' : ''}  ${new Date().toLocaleString('zh-CN')}`;
  const canvas = document.createElement('canvas');
  canvas.width = 800;
  canvas.height = 400;
  const ctx = canvas.getContext('2d')!;
  ctx.font = '18px "Microsoft YaHei", sans-serif';
  ctx.textAlign = 'center';
  const gradient = ctx.createLinearGradient(0, 0, 800, 400);
  gradient.addColorStop(0, 'rgba(255,50,50,0.12)');
  gradient.addColorStop(0.5, 'rgba(100,50,255,0.12)');
  gradient.addColorStop(1, 'rgba(50,100,255,0.12)');
  ctx.fillStyle = gradient;
  ctx.rotate((-30 * Math.PI) / 180);
  for (let y = -200; y < 600; y += 100) {
    for (let x = -400; x < 1000; x += 400) {
      ctx.fillText(text, x, y);
    }
  }
  const url = canvas.toDataURL('image/png');
  const style = document.createElement('style');
  style.id = '__shellforge_watermark__';
  style.textContent = `body::after{content:'';position:fixed;inset:0;z-index:9999;pointer-events:none;background:url(${url}) repeat;}`;
  document.head.appendChild(style);
}
