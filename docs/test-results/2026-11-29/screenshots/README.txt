页面截图状态说明
测试日期：2026-11-29

本目录当前没有 PNG、JPG 或 WebP 截图。

原因：
Qoder 内置浏览器面板未处于可见状态，页面截图被宿主视图校验拦截。
本地登录页和 131 平台监控页的截图尝试均返回：

NATIVE_BROWSER_VIEWPORT_UNAVAILABLE
The selected Browser tab did not become visible.
Open this conversation's Browser and retry activation.

处理方式：
未使用脚本点击绕过校验，未切换设备规避限制，未伪造、拼接或用 AX 文本冒充截图。
可读取的页面结构已保存到上级目录 ax-snapshots，作为辅助证据。

证据位置：
../ax-snapshots/00-local-login.txt
../ax-snapshots/01-courses.txt 至 ../ax-snapshots/20-admin-metrics.txt
../test-report.md
../page-validation.json

后续条件：
请打开本会话的 Browser 面板，使目标标签页可见后重新执行截图。
若需验证新增业务流程，还需将本地新增代码部署到 131 并保持有效登录态。
重新部署和生产数据写入必须另行获得明确授权。
