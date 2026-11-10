-- ============================================================
-- ShellForge V1.2 迁移脚本（幂等可重复执行）
-- 内容：
--   (1) exam_question 表新增 chapter_id 列（需求1：题目关联章节）
--   (2) sys_menu 表新增 component 列（需求5：动态路由组件路径）
--   (3) sys_menu 补全「章节管理」菜单节点（需求3：菜单数据一致性）
--   (4) 为每个 sys_menu 菜单节点插入 MENU 类型权限（需求4：菜单即权限）
--   (5) 回填 sys_menu.component 值（需求5）
--   (6) super-admin 角色授予所有新增权限（幂等）
-- ============================================================

-- ============================================================
-- (1) exam_question 新增 chapter_id 列
-- ============================================================
ALTER TABLE exam_question
    ADD COLUMN IF NOT EXISTS chapter_id BIGINT DEFAULT NULL COMMENT '所属章节ID' AFTER recommended_group_id;
CREATE INDEX IF NOT EXISTS idx_eq_chapter ON exam_question (chapter_id);

-- ============================================================
-- (2) sys_menu 新增 component 列（前端组件路径，相对 views/）
-- ============================================================

ALTER TABLE sys_menu
    ADD COLUMN IF NOT EXISTS component VARCHAR(256) DEFAULT NULL COMMENT '前端组件路径(相对views/)' AFTER menu_path;

-- ============================================================
-- (3) sys_menu 补全「章节管理」菜单节点（挂在学习卡片模块 54 下）
-- ============================================================
INSERT IGNORE INTO sys_menu (id, module_name, module_icon, menu_name, menu_path, parent_id, sort, status, created_at, updated_at) VALUES
  (67, NULL, NULL, '章节管理', '/chapters', 54, 55, 1, NOW(), NOW());

-- ============================================================
-- (4) 为每个 sys_menu 菜单节点(parent_id>0)插入 MENU 类型权限
--     权限码格式：menu:<sys_menu.id>
-- ============================================================
INSERT IGNORE INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT CONCAT('menu:', sm.id), CONCAT('菜单:', sm.menu_name), 'MENU', sm.id, 0, 1, NOW(), NOW()
FROM sys_menu sm
WHERE sm.parent_id IS NOT NULL AND sm.parent_id > 0
  AND NOT EXISTS (SELECT 1 FROM permission p WHERE p.menu_id = sm.id AND p.type = 'MENU');

-- ============================================================
-- (5) 回填 sys_menu.component 值（菜单节点 + 模块节点）
-- ============================================================
UPDATE sys_menu SET component = 'shellforge/host/list'            WHERE menu_path = '/hosts'                   AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/quick-command/index'  WHERE menu_path = '/hosts/quick-command'     AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/terminal-manage/index' WHERE menu_path = '/terminal-manage'        AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/exam-question/index'  WHERE menu_path = '/exam/questions'          AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/exam-list/index'      WHERE menu_path = '/exam/list'              AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/exam-record/index'    WHERE menu_path = '/exam/records'           AND component IS NULL;
UPDATE sys_menu SET component = 'system/user/index'               WHERE menu_path = '/system/user'            AND component IS NULL;
UPDATE sys_menu SET component = 'system/role/index'               WHERE menu_path = '/system/role'            AND component IS NULL;
UPDATE sys_menu SET component = 'system/menu/index'               WHERE menu_path = '/system/menu'            AND component IS NULL;
UPDATE sys_menu SET component = 'system/permission/index'         WHERE menu_path = '/system/permission'      AND component IS NULL;
UPDATE sys_menu SET component = 'system/organization/index'       WHERE menu_path = '/system/organization'    AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/operation-log/index'  WHERE menu_path = '/system/operation-log'   AND component IS NULL;
UPDATE sys_menu SET component = 'shellforge/ai-config/index'      WHERE menu_path = '/system/ai-config'       AND component IS NULL;
UPDATE sys_menu SET component = 'system/rank/index'               WHERE menu_path = '/rank'                   AND component IS NULL;
UPDATE sys_menu SET component = 'system/card/index'               WHERE menu_path = '/cards'                  AND component IS NULL;
UPDATE sys_menu SET component = 'system/knowledge-point/index'    WHERE menu_path = '/cards/knowledge-points' AND component IS NULL;
UPDATE sys_menu SET component = 'system/chapter/index'            WHERE menu_path = '/chapters'               AND component IS NULL;
-- 模块节点 component = BasicLayout
UPDATE sys_menu SET component = 'BasicLayout' WHERE (parent_id IS NULL OR parent_id = 0) AND component IS NULL;

-- ============================================================
-- (6) super-admin 角色授予所有新增权限（幂等）
-- ============================================================
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
