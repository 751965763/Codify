-- ============================================================
-- V9→回退：恢复所有实体表的 AUTO_INCREMENT
--
-- 背景：V9 迁移去掉了 AUTO_INCREMENT。现放弃雪花算法，恢复自增。
-- 特殊处理：sys_menu.id 被 fk_menu_parent + fk_permission_menu 引用，
--          需先删 FK、改列、再加回 FK。
--
-- 适用：已执行过 migration-v9-id-strategy.sql 的存量库
-- 执行：mysql -u root -p shellforge < SQL/revert-v9-id-strategy.sql
-- ============================================================

-- === sys_menu（有 FK，特殊处理） ===
ALTER TABLE sys_menu       DROP FOREIGN KEY fk_menu_parent;
ALTER TABLE permission     DROP FOREIGN KEY fk_permission_menu;
ALTER TABLE sys_menu       MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE sys_menu       ADD CONSTRAINT fk_menu_parent      FOREIGN KEY (parent_id) REFERENCES sys_menu(id) ON DELETE CASCADE;
ALTER TABLE permission     ADD CONSTRAINT fk_permission_menu  FOREIGN KEY (menu_id)   REFERENCES sys_menu(id) ON DELETE CASCADE;

-- === 无 FK 冲突的表（直接改） ===
ALTER TABLE host             MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE `user`           MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE role             MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE permission       MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE practice_session MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE practice_command MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE learning_card    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE knowledge_point  MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE card_knowledge_point MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE organization     MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE quick_command_group MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE quick_command    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE host_group       MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE exam_question    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE exam_record      MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE sys_operation_log MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
ALTER TABLE sys_ai_config    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;
