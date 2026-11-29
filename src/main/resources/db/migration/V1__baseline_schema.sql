-- ==============================================================================
-- V1：Codify 框架基线 Schema（权威 DDL）
-- ------------------------------------------------------------------------------
-- 生成方式：由 DataInitializer 兜底建表后的真实库结构 mysqldump --no-data 导出，
--           并做幂等化处理（CREATE TABLE IF NOT EXISTS、剥离 AUTO_INCREMENT 计数）。
-- 覆盖范围：框架全部 31 张表（用户/角色/权限/菜单/主机/考试/学习卡片/操作日志等）。
--           教学组织模型（edu_*）见 V2__edu_org_model.sql，工作区见 V3__ws_workspace.sql。
-- 说明：DataInitializer 的 CREATE TABLE IF NOT EXISTS 兜底继续保留 —— 对已由
--       本迁移建表的库为空操作；SQL/legacy-flyway/ 中 V1.1-V1.4 手工迁移的变更
--       已全部合并进本基线。
-- ==============================================================================

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `card_knowledge_point` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '卡片-知识点关联ID',
  `card_id` bigint NOT NULL COMMENT '卡片ID',
  `knowledge_point_id` bigint NOT NULL COMMENT '知识点ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_card_kp` (`card_id`,`knowledge_point_id`),
  KEY `idx_ckp_kp` (`knowledge_point_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='卡片-知识点关联';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `chapter` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '章节ID',
  `name` varchar(128) NOT NULL COMMENT '章节名称',
  `description` varchar(512) DEFAULT NULL COMMENT '描述',
  `sort` int NOT NULL DEFAULT '0' COMMENT '排序(升序, 越小越靠前)',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_by` bigint DEFAULT NULL COMMENT '创建人ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chapter_name` (`name`),
  KEY `idx_chapter_sort` (`sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习章节(扁平有序)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '考试ID',
  `name` varchar(128) NOT NULL COMMENT '考试（试卷）名称',
  `description` text COMMENT '考试说明',
  `start_time` datetime NOT NULL COMMENT '考试开始时间',
  `end_time` datetime NOT NULL COMMENT '考试结束时间',
  `duration_min` int NOT NULL COMMENT '考试时长（分钟）',
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/WITHDRAWN',
  `total_score` int NOT NULL DEFAULT '0' COMMENT '试卷总分（保存题目时重算）',
  `allow_reconnect` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否允许考试中重复连接主机',
  `created_by` bigint DEFAULT NULL,
  `created_at` datetime NOT NULL,
  `updated_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_exam_status` (`status`),
  KEY `idx_exam_start` (`start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上机考试';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_answer` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `session_id` bigint NOT NULL COMMENT 'FK→exam_session',
  `question_ref_id` bigint NOT NULL COMMENT 'FK→exam_question_ref',
  `question_type` varchar(16) NOT NULL COMMENT '冗余自快照：HANDS_ON/OBJECTIVE',
  `answer_content` text COMMENT '客观题作答 JSON：{selectedKeys:["A"]}；上机题为 NULL',
  `auto_score` int DEFAULT NULL COMMENT '自动分（客观题判分 / 上机题建议分）',
  `auto_detail` text COMMENT '自动判分明细 JSON',
  `manual_score` int DEFAULT NULL COMMENT '教师批阅分',
  `manual_comment` varchar(512) DEFAULT NULL COMMENT '教师评语',
  `final_score` int DEFAULT NULL COMMENT '最终分 = 教师覆盖优先，否则自动分',
  `status` varchar(16) NOT NULL DEFAULT 'UNANSWERED' COMMENT 'UNANSWERED/ANSWERED/GRADED',
  `record_id` bigint DEFAULT NULL COMMENT '上机题关联的 exam_record.id（作答凭证）',
  `answered_hosts` text COMMENT '本题连接过的主机ID数组 JSON（留痕）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ea` (`session_id`,`question_ref_id`),
  KEY `idx_ea_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生逐题作答';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_host` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `exam_id` bigint NOT NULL,
  `host_id` bigint NOT NULL COMMENT 'FK→host',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_exam_host` (`exam_id`,`host_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考试可用主机范围';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_org` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `exam_id` bigint NOT NULL,
  `org_id` bigint NOT NULL COMMENT 'FK→organization',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_exam_org` (`exam_id`,`org_id`),
  KEY `idx_eo_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考试发布组织范围';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '题目ID',
  `title` text NOT NULL COMMENT '题目要求',
  `reference_answer` text NOT NULL COMMENT '参考答案',
  `question_type` varchar(16) NOT NULL DEFAULT 'HANDS_ON' COMMENT '题目类型：HANDS_ON=上机操作题 OBJECTIVE=客观题',
  `objective_content` text COMMENT '客观题内容 JSON',
  `difficulty` varchar(16) NOT NULL COMMENT '难易程度',
  `score` int NOT NULL COMMENT '分值',
  `suggested_duration` int DEFAULT NULL COMMENT '建议练习时长',
  `is_online` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否上线',
  `visible_scope` varchar(16) NOT NULL DEFAULT 'PUBLIC' COMMENT '可见范围',
  `recommended_group_id` bigint DEFAULT NULL COMMENT '推荐快速命令分组ID',
  `chapter_id` bigint DEFAULT NULL COMMENT '所属章节ID',
  `created_by` bigint DEFAULT NULL COMMENT '创建人用户ID',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_eq_online` (`is_online`),
  KEY `idx_eq_difficulty` (`difficulty`),
  KEY `idx_eq_chapter` (`chapter_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上机题目';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_question_org` (
  `exam_question_id` bigint NOT NULL,
  `org_id` bigint NOT NULL,
  PRIMARY KEY (`exam_question_id`,`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_question_ref` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `exam_id` bigint NOT NULL COMMENT 'FK→exam',
  `question_id` bigint NOT NULL COMMENT 'FK→exam_question',
  `sort_no` int NOT NULL DEFAULT '0' COMMENT '卷内题号顺序',
  `score` int NOT NULL COMMENT '本题分值',
  `snapshot` text COMMENT '组卷时题目快照 JSON',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_eqr` (`exam_id`,`question_id`),
  KEY `idx_eqr_exam` (`exam_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考试-题目关联';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '记录ID',
  `question_id` bigint NOT NULL COMMENT '练习题目ID',
  `user_id` bigint NOT NULL COMMENT '练习用户ID',
  `host_id` bigint NOT NULL COMMENT '练习所用主机ID',
  `practice_session_id` bigint DEFAULT NULL COMMENT '关联的练习会话ID',
  `start_time` datetime NOT NULL COMMENT '开始时间',
  `end_time` datetime DEFAULT NULL COMMENT '结束时间',
  `duration_sec` int DEFAULT NULL COMMENT '实际练习时长',
  `score` int DEFAULT NULL COMMENT '得分',
  `manual_score` int DEFAULT NULL COMMENT '教师改分后的最终得分（NULL=未人工干预）',
  `adjust_comment` varchar(512) DEFAULT NULL COMMENT '最近一次改分批注',
  `score_detail` text COMMENT '评分明细',
  `ai_score` int DEFAULT NULL COMMENT 'AI评分得分',
  `ai_score_detail` text COMMENT 'AI评分明细',
  `transcript` mediumtext COMMENT '终端会话记录(命令+输出快照)',
  `submit_screenshot` varchar(1024) DEFAULT NULL COMMENT '完成练习提交的截图URL(多个逗号分隔,V14)',
  `submit_output` mediumtext COMMENT '完成练习提交的命令行结果(V14)',
  `finish_time` datetime DEFAULT NULL COMMENT '完成练习时间(V14)',
  `status` varchar(16) NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '状态',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  `exam_answer_id` bigint DEFAULT NULL COMMENT '考试作答行ID（非考试练习为 NULL）',
  PRIMARY KEY (`id`),
  KEY `idx_er_user` (`user_id`),
  KEY `idx_er_question` (`question_id`),
  KEY `idx_er_status` (`status`),
  KEY `idx_er_start_time` (`start_time`),
  KEY `idx_er_exam_answer` (`exam_answer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上机练习记录';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `exam_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `exam_id` bigint NOT NULL COMMENT 'FK→exam',
  `user_id` bigint NOT NULL COMMENT 'FK→user',
  `enter_time` datetime NOT NULL COMMENT '首次进入时间（计时起点）',
  `deadline` datetime NOT NULL COMMENT '作答截止 = min(exam.end_time, enter_time + duration_min)',
  `submit_time` datetime DEFAULT NULL,
  `duration_sec` int DEFAULT NULL COMMENT '实际用时',
  `status` varchar(16) NOT NULL DEFAULT 'ENTERED' COMMENT 'ENTERED/SUBMITTED/AUTO_SUBMITTED',
  `total_score` int DEFAULT NULL COMMENT '总分 = 各 exam_answer.final_score 之和',
  `review_status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待批阅/DONE已批阅',
  `review_comment` varchar(512) DEFAULT NULL COMMENT '总评语',
  `reviewed_by` bigint DEFAULT NULL,
  `reviewed_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_es` (`exam_id`,`user_id`),
  KEY `idx_es_user` (`user_id`),
  KEY `idx_es_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生考试作答记录';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `host` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主机ID',
  `name` varchar(128) DEFAULT NULL COMMENT '主机名称',
  `ip` varchar(64) NOT NULL COMMENT '主机IP',
  `port` int NOT NULL DEFAULT '22' COMMENT 'SSH端口',
  `username` varchar(128) NOT NULL COMMENT '登录用户名',
  `auth_type` varchar(16) NOT NULL COMMENT '认证方式：PASSWORD/KEY',
  `password_enc` varchar(512) DEFAULT NULL COMMENT '加密后的登录密码',
  `private_key_enc` text COMMENT '加密后的私钥',
  `passphrase_enc` varchar(512) DEFAULT NULL COMMENT '加密后的私钥口令',
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否启用：1启用 0禁用',
  `group_id` bigint DEFAULT NULL COMMENT '所属主机分组ID',
  `user_id` bigint DEFAULT NULL COMMENT '创建者用户ID',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_host_ip_port_user` (`ip`,`port`,`username`),
  KEY `idx_host_group` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SSH主机';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `host_group` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主机分组ID',
  `user_id` bigint DEFAULT NULL COMMENT '创建者用户ID',
  `name` varchar(128) NOT NULL COMMENT '分组名称',
  `description` varchar(255) DEFAULT NULL COMMENT '描述',
  `parent_id` bigint DEFAULT NULL COMMENT '父级分组ID',
  `sort` int DEFAULT NULL COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_hg_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='主机分组';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `knowledge_point` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '知识点ID',
  `name` varchar(128) NOT NULL COMMENT '知识点名称',
  `description` varchar(512) DEFAULT NULL COMMENT '描述',
  `category` varchar(64) DEFAULT NULL COMMENT '分类',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识点';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `learning_card` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '学习卡片ID',
  `title` varchar(255) NOT NULL COMMENT '标题',
  `content` text NOT NULL COMMENT '内容',
  `difficulty` varchar(16) NOT NULL COMMENT '难度：EASY/MEDIUM/HARD',
  `tags` varchar(512) DEFAULT NULL COMMENT '标签',
  `bg_color` varchar(512) DEFAULT NULL COMMENT '背景色(渐变CSS)',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `chapter_id` bigint DEFAULT NULL COMMENT '所属章节ID',
  `required_duration_sec` int DEFAULT NULL COMMENT '要求学习时长(秒), >=15',
  `created_by` bigint DEFAULT NULL COMMENT '创建人ID',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_lc_difficulty` (`difficulty`),
  KEY `idx_lc_chapter` (`chapter_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习卡片';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `learning_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '学习记录ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `card_id` bigint NOT NULL COMMENT '卡片ID',
  `chapter_id` bigint DEFAULT NULL COMMENT '章节ID(冗余, 便于统计)',
  `status` varchar(16) NOT NULL DEFAULT 'LEARNING' COMMENT '状态：LEARNING/DONE',
  `accumulated_duration_sec` int NOT NULL DEFAULT '0' COMMENT '累计学习时长(秒)',
  `required_duration_sec` int NOT NULL DEFAULT '15' COMMENT '要求时长(秒)',
  `started_at` datetime DEFAULT NULL COMMENT '首次开始时间',
  `completed_at` datetime DEFAULT NULL COMMENT '完成时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_lr_user_card` (`user_id`,`card_id`),
  KEY `idx_lr_user` (`user_id`),
  KEY `idx_lr_chapter` (`chapter_id`),
  KEY `idx_lr_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习记录(按用户-卡片)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `organization` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '组织ID',
  `name` varchar(128) NOT NULL COMMENT '组织名称',
  `code` varchar(64) NOT NULL COMMENT '组织编码',
  `description` varchar(255) DEFAULT NULL COMMENT '组织描述',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_org_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='组织';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `permission` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '权限ID',
  `code` varchar(128) NOT NULL COMMENT '权限码（唯一）',
  `name` varchar(64) NOT NULL COMMENT '权限名称',
  `type` varchar(16) NOT NULL DEFAULT 'BUTTON' COMMENT '权限类型：MENU或BUTTON',
  `menu_id` bigint DEFAULT NULL,
  `sort` int DEFAULT '0' COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_permission_code` (`code`),
  KEY `idx_permission_menu` (`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限（MENU菜单权限+BUTTON按钮权限）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `practice_command` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '练习命令ID',
  `session_id` bigint NOT NULL COMMENT '会话ID',
  `seq` int NOT NULL COMMENT '命令序号',
  `content` text COMMENT '命令内容',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_pc_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='练习命令';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `practice_session` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '练习会话ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `host_id` bigint DEFAULT NULL COMMENT '关联主机ID',
  `start_time` datetime NOT NULL COMMENT '开始时间',
  `end_time` datetime DEFAULT NULL COMMENT '结束时间',
  `duration_sec` int DEFAULT NULL COMMENT '时长（秒）',
  `command_count` int DEFAULT '0' COMMENT '命令数',
  `score` int DEFAULT NULL COMMENT '评分',
  `status` varchar(16) NOT NULL COMMENT '状态：ONGOING/SCORED',
  `rule_version` varchar(32) DEFAULT NULL COMMENT '评分规则版本',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_ps_user` (`user_id`),
  KEY `idx_ps_host` (`host_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='练习会话';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `quick_command` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '快速命令ID',
  `group_id` bigint NOT NULL COMMENT '所属分组ID',
  `name` varchar(128) NOT NULL COMMENT '命令名称',
  `content` text NOT NULL COMMENT '命令内容',
  `sort` int DEFAULT NULL COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_qc_group_name` (`group_id`,`name`),
  KEY `idx_qc_group` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='快速命令';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `quick_command_group` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '快速命令分组ID',
  `user_id` bigint DEFAULT NULL COMMENT '创建者用户ID',
  `name` varchar(128) NOT NULL COMMENT '分组名称',
  `description` varchar(255) DEFAULT NULL COMMENT '描述',
  `sort` int DEFAULT NULL COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_qcg_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='快速命令分组';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  `name` varchar(64) NOT NULL COMMENT '角色名称',
  `code` varchar(64) NOT NULL COMMENT '角色编码（唯一）',
  `description` varchar(255) DEFAULT NULL COMMENT '角色描述',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `role_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '角色-权限关联ID',
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `permission_id` bigint NOT NULL COMMENT '权限ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`permission_id`),
  KEY `idx_rp_perm` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色-权限关联';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `score_adjust_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `target_type` varchar(16) NOT NULL COMMENT 'EXAM_RECORD / EXAM_ANSWER',
  `target_id` bigint NOT NULL,
  `old_score` int DEFAULT NULL,
  `new_score` int DEFAULT NULL,
  `comment` varchar(512) DEFAULT NULL,
  `operator_id` bigint NOT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_sal_target` (`target_type`,`target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='改分留痕';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `sys_ai_config` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '配置ID',
  `provider` varchar(64) NOT NULL COMMENT '大模型提供商标识',
  `base_url` varchar(512) NOT NULL COMMENT 'API Base URL',
  `api_key_enc` varchar(512) NOT NULL COMMENT 'API Key（加密存储）',
  `model_name` varchar(128) NOT NULL COMMENT '模型名称',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI配置';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `sys_menu` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '菜单节点ID',
  `module_name` varchar(64) DEFAULT NULL COMMENT '模块名称（仅parent_id=0的模块节点填写）',
  `module_icon` varchar(64) DEFAULT NULL COMMENT '模块图标组件名',
  `menu_name` varchar(64) DEFAULT NULL COMMENT '菜单名称（仅parent_id>0的菜单节点填写）',
  `menu_path` varchar(256) DEFAULT NULL COMMENT '菜单路由路径',
  `component` varchar(256) DEFAULT NULL COMMENT '前端组件路径(相对views/)',
  `parent_id` bigint NOT NULL DEFAULT '0' COMMENT '父节点ID，0=根模块',
  `sort` int NOT NULL DEFAULT '0' COMMENT '排序号',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用，0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_menu_parent` (`parent_id`),
  KEY `idx_menu_sort` (`parent_id`,`sort`)
  -- 无外键：parent_id=0 表示根模块，自引用外键与该约定冲突（V1.1 修订）
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜单管理';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `sys_operation_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  `oper_user` varchar(128) NOT NULL COMMENT '操作人用户名',
  `oper_path` varchar(255) NOT NULL COMMENT '请求路径',
  `oper_type` varchar(32) NOT NULL COMMENT '操作类型',
  `oper_time` datetime NOT NULL COMMENT '操作时间',
  `oper_ip` varchar(64) DEFAULT NULL COMMENT '操作IP',
  `user_agent` varchar(512) DEFAULT NULL COMMENT '浏览器User-Agent',
  `request_method` varchar(10) DEFAULT NULL COMMENT '请求方法',
  `response_status` int DEFAULT NULL COMMENT 'HTTP响应状态码',
  `duration_ms` int DEFAULT NULL COMMENT '接口执行耗时',
  `oper_param` text COMMENT '请求参数摘要',
  `created_at` datetime NOT NULL COMMENT '记录创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_ol_oper_time` (`oper_time`),
  KEY `idx_ol_oper_user` (`oper_user`),
  KEY `idx_ol_oper_type` (`oper_type`),
  KEY `idx_ol_oper_path` (`oper_path`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统操作日志';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `sys_watermark_config` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '配置ID（固定=1，全局单行）',
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否启用：1启用 0禁用',
  `content` varchar(255) NOT NULL DEFAULT 'Codify' COMMENT '水印文本内容',
  `font_color` varchar(64) NOT NULL DEFAULT 'rgba(0,0,0,0.12)' COMMENT '文字颜色(rgba)',
  `font_size` varchar(16) NOT NULL DEFAULT '16px' COMMENT '字号(带px)',
  `rows` int NOT NULL DEFAULT '2' COMMENT '水印行数',
  `rotate` int NOT NULL DEFAULT '30' COMMENT '旋转角度: 0/30/-30/90',
  `global_alpha` decimal(3,2) NOT NULL DEFAULT '0.25' COMMENT '不透明度 0-1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='水印全局配置（单行）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username` varchar(64) NOT NULL COMMENT '登录用户名',
  `nickname` varchar(64) DEFAULT NULL COMMENT '昵称',
  `password_enc` varchar(512) DEFAULT NULL COMMENT 'BCrypt加密后的密码',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `email` varchar(128) DEFAULT NULL COMMENT '邮箱',
  `phone` varchar(32) DEFAULT NULL COMMENT '手机号',
  `last_login_time` datetime DEFAULT NULL COMMENT '最后登录时间',
  `login_fail_count` int DEFAULT '0' COMMENT '连续登录失败次数',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  `created_by` bigint DEFAULT NULL COMMENT '创建人ID',
  `org_id` bigint DEFAULT NULL COMMENT '所属组织ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户-角色关联ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `role_id` bigint NOT NULL COMMENT '角色ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`),
  KEY `idx_user_role_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户-角色关联';
/*!40101 SET character_set_client = @saved_cs_client */;
