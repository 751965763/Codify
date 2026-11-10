-- ============================================================
-- ShellForge V1.3 迁移脚本（幂等可重复执行）
-- 内容：
--   将「章节管理」(/chapters, id=67) 从「学习卡片」模块(54)下提升为
--   独立顶级模块，对齐 shellforge.ts 路由结构。
--
-- 背景：
--   V1.2 把 /chapters 挂在学习卡片模块(54)下，但 /chapters 的 menu_path
--   不以 /cards 为前缀。前端 transformMenuNodes 按模块前缀裁剪子菜单
--   相对路径时，对 /chapters 计算出 relativePath='' ，与 /cards 索引路由
--   形成两个同级 path='' 子路由冲突，导致：
--     - 章节管理菜单点击后实际命中 /cards 索引路由
--     - /cards 与 /chapters 互相覆盖，路由错乱
--   改为顶级模块后，/chapters 作为独立路由存在，冲突消除。
-- ============================================================

-- (1) 若 id=67 不存在则创建为顶级模块（幂等）
INSERT IGNORE INTO sys_menu
  (id, module_name, module_icon, menu_name, menu_path, parent_id, sort, status, component, created_at, updated_at)
VALUES
  (67, '章节管理', 'lucide:layers', NULL, '/chapters', 0, 51, 1, 'system/chapter/index', NOW(), NOW());

-- (2) 若已存在但挂在子模块下，提升为顶级模块并补全模块字段
--     （无论之前 parent_id 是多少，统一修正为顶级模块）
UPDATE sys_menu
SET parent_id   = 0,
    module_name = '章节管理',
    module_icon = 'lucide:layers',
    menu_name   = NULL,
    component   = COALESCE(component, 'system/chapter/index')
WHERE id = 67;


