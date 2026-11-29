-- =============================================================================
-- V10：上机练习接入编程工作台（代码练习）与学生撤回
-- host_id 改为可空：代码练习不依赖 SSH 主机；workspace_id/snapshot_id 记录
-- 提交所在的课程工作区与提交瞬间生成的代码快照；revoke_time 记录撤回时间。
-- 撤回状态复用 status 列（VARCHAR(16)）写入 REVOKED，无需变更列定义。
-- =============================================================================

ALTER TABLE `exam_record`
  MODIFY COLUMN `host_id` bigint NULL COMMENT '练习所用主机ID（代码练习为空）',
  ADD COLUMN `workspace_id` bigint NULL COMMENT '编程工作台工作区ID（代码练习）' AFTER `practice_session_id`,
  ADD COLUMN `snapshot_id` bigint NULL COMMENT '提交代码时生成的快照ID（code_snapshot.id）' AFTER `workspace_id`,
  ADD COLUMN `revoke_time` datetime NULL COMMENT '学生撤回时间（status=REVOKED 时有值）' AFTER `finish_time`;

ALTER TABLE `exam_record`
  ADD KEY `idx_er_workspace` (`workspace_id`),
  ADD KEY `idx_er_snapshot` (`snapshot_id`);
