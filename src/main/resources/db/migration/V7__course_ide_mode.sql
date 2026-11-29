-- ==============================================================================
-- 课程级 IDE 模式开关（Monaco 内置编辑器 / 容器化 code-server）
-- ------------------------------------------------------------------------------
-- 灰度策略：默认 MONACO，保持现有工作台不变；教师按课程切换为 CODE_SERVER 后，
-- 工作台主编辑区改为 code-server iframe（文件树/预览/快照/发布等工具条保留）。
-- ==============================================================================
ALTER TABLE edu_course
    ADD COLUMN ide_mode VARCHAR(16) NOT NULL DEFAULT 'MONACO'
        COMMENT 'IDE 模式：MONACO=内置编辑器 / CODE_SERVER=容器化 VS Code' AFTER template_type;
