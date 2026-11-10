-- MySQL dump 10.13  Distrib 8.4.11, for Linux (x86_64)
--
-- Host: localhost    Database: shellforge
-- ------------------------------------------------------
-- Server version	8.4.11

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `card_knowledge_point`
--

DROP TABLE IF EXISTS `card_knowledge_point`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `card_knowledge_point` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `card_id` bigint NOT NULL COMMENT '卡片ID',
  `knowledge_point_id` bigint NOT NULL COMMENT '知识点ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_card_kp` (`card_id`,`knowledge_point_id`),
  KEY `idx_ckp_kp` (`knowledge_point_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='卡片-知识点关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `card_knowledge_point`
--

LOCK TABLES `card_knowledge_point` WRITE;
/*!40000 ALTER TABLE `card_knowledge_point` DISABLE KEYS */;
/*!40000 ALTER TABLE `card_knowledge_point` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `chapter`
--

DROP TABLE IF EXISTS `chapter`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `chapter` (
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
) ENGINE=InnoDB AUTO_INCREMENT=16 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习章节(扁平有序)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `chapter`
--

LOCK TABLES `chapter` WRITE;
/*!40000 ALTER TABLE `chapter` DISABLE KEYS */;
INSERT INTO `chapter` VALUES (1,'第二章 常用命令',NULL,1,1,1,'2026-08-02 04:02:11','2026-09-13 10:25:14'),(4,'第一章 系统安装与服务控制',NULL,0,1,1,'2026-08-04 14:38:31','2026-09-13 10:25:04'),(5,'第三章 目录和文件管理',NULL,2,1,1,'2026-09-13 10:25:38','2026-09-13 10:29:39'),(6,'第四章 程序安装及管理',NULL,3,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(7,'第五章 账号和权限管理',NULL,4,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(8,'第六章 章 磁盘和文件系统管理(1)',NULL,5,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(9,'第七章 章 磁盘和文件系统管理(2)',NULL,6,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(10,'第八章 进程和计划任务管理',NULL,7,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(11,'第九章 分析和排查系统故障',NULL,8,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(12,'第十章 Linux网络基础设置',NULL,9,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(13,'第十一章 Samba文件共享服务',NULL,10,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(14,'第十二章 FTP文件传输服务',NULL,11,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38'),(15,'第十三章 DNS域名共享服务',NULL,12,1,1,'2026-09-13 10:25:38','2026-09-13 10:25:38');
/*!40000 ALTER TABLE `chapter` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `exam_question`
--

DROP TABLE IF EXISTS `exam_question`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `exam_question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` text NOT NULL COMMENT '题目要求（支持Markdown，含<!--page-->分页标记）',
  `name` varchar(256) DEFAULT NULL COMMENT '题目名称',
  `reference_answer` text NOT NULL COMMENT '参考答案（JSON格式，含type/version/commands/options）',
  `difficulty` varchar(16) NOT NULL COMMENT '难易程度：EASY/MEDIUM/HARD',
  `score` int NOT NULL COMMENT '分值（满分，正整数）',
  `suggested_duration` int DEFAULT NULL COMMENT '建议练习时长（分钟，非必填）',
  `is_online` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否上线：0=下线 1=上线',
  `visible_scope` varchar(16) NOT NULL DEFAULT 'PUBLIC' COMMENT '可见范围：PUBLIC/ORGANIZATION',
  `recommended_group_id` bigint DEFAULT NULL COMMENT '推荐快速命令分组ID（FK→quick_command_group，非必填）',
  `chapter_id` bigint DEFAULT NULL COMMENT '所属章节ID',
  `created_by` bigint DEFAULT NULL COMMENT '创建人用户ID',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_eq_online` (`is_online`),
  KEY `idx_eq_difficulty` (`difficulty`),
  KEY `idx_eq_chapter` (`chapter_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上机题目';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `exam_question`
--

LOCK TABLES `exam_question` WRITE;
/*!40000 ALTER TABLE `exam_question` DISABLE KEYS */;
INSERT INTO `exam_question` VALUES (1,'![image.png](/uploads/202609/9c54a72ad1c74f3bb9ce0f95999b39b5.png)\n1\n2\n2\n3','998','9898','EASY',10,NULL,1,'PUBLIC',NULL,4,1,'2026-08-01 15:13:18','2026-09-13 21:39:39'),(2,'11','55','111','EASY',10,NULL,0,'PUBLIC',NULL,4,1,'2026-08-01 15:13:24','2026-08-05 13:35:35');
/*!40000 ALTER TABLE `exam_question` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `exam_question_org`
--

DROP TABLE IF EXISTS `exam_question_org`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `exam_question_org` (
  `exam_question_id` bigint NOT NULL,
  `org_id` bigint NOT NULL,
  PRIMARY KEY (`exam_question_id`,`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `exam_question_org`
--

LOCK TABLES `exam_question_org` WRITE;
/*!40000 ALTER TABLE `exam_question_org` DISABLE KEYS */;
/*!40000 ALTER TABLE `exam_question_org` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `exam_record`
--

DROP TABLE IF EXISTS `exam_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `exam_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `question_id` bigint NOT NULL COMMENT '练习题目ID（FK→exam_question）',
  `user_id` bigint NOT NULL COMMENT '练习用户ID（FK→user）',
  `host_id` bigint NOT NULL COMMENT '练习所用主机ID（FK→host）',
  `practice_session_id` bigint DEFAULT NULL COMMENT '关联的练习会话ID（FK→practice_session，用于命令采集）',
  `start_time` datetime NOT NULL COMMENT '开始时间（进入练习页面时创建）',
  `end_time` datetime DEFAULT NULL COMMENT '结束时间（提交评分时填入）',
  `duration_sec` int DEFAULT NULL COMMENT '实际练习时长（秒）',
  `score` int DEFAULT NULL COMMENT '得分（提交评分后填入，NULL=未评分）',
  `score_detail` text COMMENT '评分明细（JSON：{matched,total,rate,details:[{expected,actual,match}]}）',
  `ai_score` int DEFAULT NULL COMMENT 'AI评分得分（NULL=未进行AI评分）',
  `ai_score_detail` text COMMENT 'AI评分明细（JSON: {score,maxScore,comment,deductions}）',
  `status` varchar(16) NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '状态：IN_PROGRESS/SUBMITTED/GRADED/ABANDONED',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_er_user` (`user_id`),
  KEY `idx_er_question` (`question_id`),
  KEY `idx_er_status` (`status`),
  KEY `idx_er_start_time` (`start_time`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上机练习记录';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `exam_record`
--

LOCK TABLES `exam_record` WRITE;
/*!40000 ALTER TABLE `exam_record` DISABLE KEYS */;
INSERT INTO `exam_record` VALUES (1,2,1,1,18,'2026-08-05 02:30:25',NULL,NULL,NULL,NULL,NULL,NULL,'IN_PROGRESS','2026-08-05 02:30:25','2026-08-05 02:30:25'),(2,1,1,1,23,'2026-09-13 21:39:49',NULL,NULL,NULL,NULL,NULL,NULL,'IN_PROGRESS','2026-09-13 21:39:49','2026-09-13 21:39:49'),(3,1,1,1,24,'2026-09-15 01:59:44',NULL,NULL,NULL,NULL,NULL,NULL,'IN_PROGRESS','2026-09-15 01:59:44','2026-09-15 01:59:44');
/*!40000 ALTER TABLE `exam_record` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `host`
--

DROP TABLE IF EXISTS `host`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `host` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(128) DEFAULT NULL COMMENT '主机名称',
  `ip` varchar(64) NOT NULL COMMENT '主机IP',
  `port` int NOT NULL DEFAULT '22' COMMENT 'SSH端口',
  `username` varchar(128) NOT NULL COMMENT '登录用户名',
  `auth_type` varchar(16) NOT NULL COMMENT '认证方式：PASSWORD/KEY',
  `password_enc` varchar(512) DEFAULT NULL COMMENT '加密后的登录密码',
  `private_key_enc` text COMMENT '加密后的私钥',
  `passphrase_enc` varchar(512) DEFAULT NULL COMMENT '加密后的私钥口令',
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否启用：1启用 0禁用',
  `group_id` bigint DEFAULT NULL COMMENT '所属主机分组ID（可空=未分组）',
  `user_id` bigint DEFAULT NULL COMMENT '创建者用户ID（多租户隔离）',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_host_ip_port_user` (`ip`,`port`,`username`),
  KEY `idx_host_group` (`group_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SSH主机';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `host`
--

LOCK TABLES `host` WRITE;
/*!40000 ALTER TABLE `host` DISABLE KEYS */;
INSERT INTO `host` VALUES (1,'虚拟机1','192.168.189.128',22,'root','PASSWORD','7pnMyTWmZZiljNj7jpBCofry5sqmEygeC9J3+LovfetwkDhk3mo=',NULL,NULL,1,NULL,1,'2026-08-03 13:21:19','2026-09-13 21:39:26'),(2,'1','192.168.189.128',22,'250903Z172','PASSWORD','2P+OhV0hhyMrsE+u5lvC9B4oX/2xNo8e6LNeacABkifNbrYYCsg=',NULL,NULL,1,NULL,474,'2026-09-13 21:24:33','2026-09-13 21:24:33');
/*!40000 ALTER TABLE `host` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `host_group`
--

DROP TABLE IF EXISTS `host_group`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `host_group` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL COMMENT '创建者用户ID（多租户隔离）',
  `name` varchar(128) NOT NULL COMMENT '分组名称',
  `description` varchar(255) DEFAULT NULL COMMENT '描述',
  `parent_id` bigint DEFAULT NULL COMMENT '父级分组ID（自关联，可多级）',
  `sort` int DEFAULT NULL COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_hg_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='主机分组（树形自关联）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `host_group`
--

LOCK TABLES `host_group` WRITE;
/*!40000 ALTER TABLE `host_group` DISABLE KEYS */;
/*!40000 ALTER TABLE `host_group` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `knowledge_point`
--

DROP TABLE IF EXISTS `knowledge_point`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `knowledge_point` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(128) NOT NULL COMMENT '知识点名称',
  `description` varchar(512) DEFAULT NULL COMMENT '描述',
  `category` varchar(64) DEFAULT NULL COMMENT '分类',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识点';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `knowledge_point`
--

LOCK TABLES `knowledge_point` WRITE;
/*!40000 ALTER TABLE `knowledge_point` DISABLE KEYS */;
INSERT INTO `knowledge_point` VALUES (1,'系统管理','2','系统管理','2026-08-03 08:46:45','2026-09-13 10:30:37'),(2,'删除',NULL,'删除','2026-08-04 07:08:26','2026-09-13 10:30:47'),(3,'创建',NULL,'命令','2026-08-04 14:40:23','2026-09-13 10:30:23');
/*!40000 ALTER TABLE `knowledge_point` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `learning_card`
--

DROP TABLE IF EXISTS `learning_card`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `learning_card` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(255) NOT NULL COMMENT '标题',
  `content` text NOT NULL COMMENT '内容',
  `difficulty` varchar(16) NOT NULL COMMENT '难度：EASY/MEDIUM/HARD',
  `tags` varchar(512) DEFAULT NULL COMMENT '标签（逗号分隔）',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `chapter_id` bigint DEFAULT NULL COMMENT '所属章节ID',
  `required_duration_sec` int DEFAULT NULL COMMENT '要求学习时长(秒), >=15',
  `created_by` bigint DEFAULT NULL COMMENT '创建人ID',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  `bg_color` varchar(512) DEFAULT NULL COMMENT '背景色(渐变CSS)',
  PRIMARY KEY (`id`),
  KEY `idx_lc_difficulty` (`difficulty`),
  KEY `idx_lc_chapter` (`chapter_id`)
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习卡片';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `learning_card`
--

LOCK TABLES `learning_card` WRITE;
/*!40000 ALTER TABLE `learning_card` DISABLE KEYS */;
INSERT INTO `learning_card` VALUES (2,'3','33','EASY',NULL,1,6,20,1,'2026-08-01 15:12:00','2026-09-13 10:31:33','linear-gradient(135deg, #f5f5f5, #e0e0e0, #c6d0dc)'),(3,'112','111','EASY',NULL,1,1,15,1,'2026-08-03 08:46:23','2026-08-05 07:45:29','linear-gradient(135deg, #f0e0ff, #d0b0f0)'),(4,'1','11','EASY',NULL,1,5,15,1,'2026-08-05 07:52:49','2026-09-13 10:31:26','linear-gradient(135deg, #e8f4fd, #a0d2f5, #6fb6ec)'),(5,'11','1','EASY',NULL,1,8,15,1,'2026-08-05 07:52:53','2026-09-13 10:31:39','linear-gradient(135deg, #e0f0ff, #b0d8ff, #7fb6f0)'),(6,'11','1','MEDIUM',NULL,1,4,15,1,'2026-08-05 07:52:57','2026-09-13 09:52:53','linear-gradient(135deg, #f0e0ff, #d0b0f0, #b088e0)'),(7,'1','1','EASY',NULL,1,1,15,1,'2026-08-05 07:53:09','2026-09-13 10:31:21','linear-gradient(135deg, #e0fff8, #b0f0e0, #7fd8c4)'),(8,'1','![image.png](/uploads/202609/eeaa7cb6fdb34ab5b61bf18e15f5c54b.png)','EASY',NULL,1,4,15,1,'2026-09-13 11:00:16','2026-09-13 11:00:16',NULL),(9,'1','![image.png](/uploads/202609/a96268b306bb4dffa313ff6d5f3e0e68.png)','EASY',NULL,1,1,15,1,'2026-09-13 11:03:02','2026-09-13 11:03:02',NULL),(10,'1','![image.png](/uploads/202609/04629e5a70ca41089218338162376f7d.png)','EASY',NULL,1,NULL,15,1,'2026-09-13 11:12:36','2026-09-13 11:12:36',NULL),(11,'11','![image.png](/uploads/202609/351b3ae26de4461ca92301f166437bc2.png)![image.png](/uploads/202609/f76d92a65ec44ee79481d7e78649d680.png)\n\n\n\n\n\n\n\n1\n1\n2\n1\n2\n1\n2\n1\n23\n1\n23\n1\n23\n1\n\n\n123\n1\n\n1\n\n\n1\n\n1\n1\n1\n2\n1\n3\n12\n31\n23\n1\n23\n12\n3\n111111111111111111\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n1','EASY',NULL,1,4,15,1,'2026-09-13 11:12:49','2026-09-13 12:32:13',NULL),(12,'2','![image.png](/uploads/202609/2dff3bc8def949aa949941401c60222b.png)\n\n\n33\n34\n\n3\n434\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n333\n\n\n3\n3\n\n3\n\n\n3\n3\n','EASY',NULL,1,4,15,1,'2026-09-13 21:35:13','2026-09-13 21:35:13',NULL);
/*!40000 ALTER TABLE `learning_card` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `learning_record`
--

DROP TABLE IF EXISTS `learning_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `learning_record` (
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
) ENGINE=InnoDB AUTO_INCREMENT=14 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学习记录(按用户-卡片)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `learning_record`
--

LOCK TABLES `learning_record` WRITE;
/*!40000 ALTER TABLE `learning_record` DISABLE KEYS */;
INSERT INTO `learning_record` VALUES (1,1,3,1,'DONE',15,15,'2026-08-03 10:38:56','2026-08-03 10:39:11','2026-08-03 10:38:56','2026-08-03 10:39:11'),(2,1,2,NULL,'DONE',15,15,'2026-08-03 10:39:22','2026-08-03 10:39:37','2026-08-03 10:39:22','2026-08-03 10:39:37'),(3,1,7,NULL,'LEARNING',5,15,'2026-09-13 09:53:26',NULL,'2026-09-13 09:53:26','2026-09-13 10:38:50'),(4,1,5,NULL,'LEARNING',0,15,'2026-09-13 09:53:35',NULL,'2026-09-13 09:53:35','2026-09-13 09:53:35'),(5,1,6,4,'DONE',15,15,'2026-09-13 10:13:48','2026-09-13 10:14:03','2026-09-13 10:13:48','2026-09-13 10:14:03'),(6,1,8,4,'DONE',15,15,'2026-09-13 11:00:19','2026-09-13 11:00:39','2026-09-13 11:00:19','2026-09-13 11:00:39'),(7,1,9,1,'LEARNING',0,15,'2026-09-13 11:03:10',NULL,'2026-09-13 11:03:10','2026-09-13 11:03:10'),(8,1,11,4,'DONE',15,15,'2026-09-13 11:12:58','2026-09-13 12:32:33','2026-09-13 11:12:58','2026-09-13 12:32:33'),(9,1,12,4,'LEARNING',0,15,'2026-09-13 21:35:20',NULL,'2026-09-13 21:35:20','2026-09-13 21:35:20'),(10,204,12,4,'LEARNING',5,15,'2026-09-13 21:37:08',NULL,'2026-09-13 21:37:08','2026-09-13 21:37:13'),(11,204,6,4,'LEARNING',0,15,'2026-09-13 21:37:15',NULL,'2026-09-13 21:37:15','2026-09-13 21:37:15'),(12,204,11,4,'LEARNING',0,15,'2026-09-13 21:37:17',NULL,'2026-09-13 21:37:17','2026-09-13 21:37:17'),(13,476,12,4,'LEARNING',0,15,'2026-09-13 22:13:17',NULL,'2026-09-13 22:13:17','2026-09-13 22:13:17');
/*!40000 ALTER TABLE `learning_record` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `organization`
--

DROP TABLE IF EXISTS `organization`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `organization` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(128) NOT NULL COMMENT '组织名称',
  `code` varchar(64) NOT NULL COMMENT '组织编码（唯一）',
  `description` varchar(255) DEFAULT NULL COMMENT '组织描述',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_org_code` (`code`)
) ENGINE=InnoDB AUTO_INCREMENT=18 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='组织';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `organization`
--

LOCK TABLES `organization` WRITE;
/*!40000 ALTER TABLE `organization` DISABLE KEYS */;
INSERT INTO `organization` VALUES (7,'2025信息4班','2025secret4',NULL,1,'2026-09-13 10:15:36','2026-09-13 10:15:36'),(8,'2025信息5班','2025secret5',NULL,1,'2026-09-13 10:15:46','2026-09-13 10:15:46'),(9,'2025信息2班','2025secret2',NULL,1,'2026-09-13 10:16:25','2026-09-13 10:16:25'),(10,'2025信息3班','2025secret3',NULL,1,'2026-09-13 10:16:38','2026-09-13 10:16:48'),(11,'2025信息6班','2025secret6',NULL,1,'2026-09-13 10:17:06','2026-09-13 10:17:06'),(12,'2025信息7班','2025secret7',NULL,1,'2026-09-13 10:17:16','2026-09-13 10:17:16');
/*!40000 ALTER TABLE `organization` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `permission`
--

DROP TABLE IF EXISTS `permission`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(128) NOT NULL COMMENT '权限码（唯一，如 user:list / menu:list）',
  `name` varchar(64) NOT NULL COMMENT '权限名称',
  `type` varchar(16) NOT NULL DEFAULT 'BUTTON' COMMENT '权限类型（V8仅BUTTON；保留列做兼容）',
  `menu_id` bigint DEFAULT NULL,
  `sort` int DEFAULT '0' COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_permission_code` (`code`),
  KEY `idx_permission_menu` (`menu_id`)
) ENGINE=InnoDB AUTO_INCREMENT=130 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限（按钮操作，V8仅BUTTON类型）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `permission`
--

LOCK TABLES `permission` WRITE;
/*!40000 ALTER TABLE `permission` DISABLE KEYS */;
INSERT INTO `permission` VALUES (1,'host:list','host:list','BUTTON',33,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(2,'host:add','host:add','BUTTON',33,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(3,'host:update','host:update','BUTTON',33,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(4,'host:delete','host:delete','BUTTON',33,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(5,'user:list','user:list','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(6,'user:add','user:add','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(7,'user:update','user:update','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(8,'user:delete','user:delete','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(9,'user:assign','user:assign','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(10,'role:list','role:list','BUTTON',36,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(11,'role:add','role:add','BUTTON',36,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(12,'role:update','role:update','BUTTON',36,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(13,'role:delete','role:delete','BUTTON',36,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(14,'role:assign','role:assign','BUTTON',36,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(15,'permission:list','permission:list','BUTTON',37,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(16,'permission:add','permission:add','BUTTON',37,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(17,'permission:update','permission:update','BUTTON',37,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(18,'permission:delete','permission:delete','BUTTON',37,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(19,'rank:list','rank:list','BUTTON',39,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(20,'card:list','card:list','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(21,'card:add','card:add','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(22,'card:update','card:update','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(23,'card:delete','card:delete','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(24,'knowledge:list','knowledge:list','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(25,'knowledge:add','knowledge:add','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(26,'knowledge:update','knowledge:update','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(27,'knowledge:delete','knowledge:delete','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(28,'ssh:connect','ssh:connect','BUTTON',33,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(29,'organization:list','organization:list','BUTTON',38,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(30,'organization:add','organization:add','BUTTON',38,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(31,'organization:update','organization:update','BUTTON',38,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(32,'organization:delete','organization:delete','BUTTON',38,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(41,'host:export','主机导出','BUTTON',33,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(42,'user:export','用户导出','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(43,'role:export','角色导出','BUTTON',36,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(44,'permission:export','权限导出','BUTTON',37,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(45,'organization:export','组织导出','BUTTON',38,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(46,'card:export','学习卡片导出','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(47,'knowledge:export','知识点导出','BUTTON',40,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(48,'rank:export','排名导出','BUTTON',39,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(49,'user:enable','启用用户','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(50,'user:disable','禁用用户','BUTTON',35,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(51,'rank:refresh','刷新排名','BUTTON',39,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(57,'command:list','command:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(58,'command:add','command:add','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(59,'command:update','command:update','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(60,'command:delete','command:delete','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(61,'command:export','command:export','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(62,'command:group:list','command:group:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(63,'command:group:add','command:group:add','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(64,'command:group:update','command:group:update','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(65,'command:group:delete','command:group:delete','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(66,'host-group:list','host-group:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(67,'host-group:add','host-group:add','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(68,'host-group:update','host-group:update','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(69,'host-group:delete','host-group:delete','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(70,'terminal:list','terminal:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(71,'terminal:create','terminal:create','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(72,'command:*','command:*','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(73,'command:group:*','command:group:*','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(74,'host-group:*','host-group:*','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(75,'terminal:*','terminal:*','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(76,'exam:question:list','exam:question:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(77,'exam:question:add','exam:question:add','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(78,'exam:question:update','exam:question:update','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(79,'exam:question:delete','exam:question:delete','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(80,'exam:question:online','exam:question:online','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(81,'exam:question:offline','exam:question:offline','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(82,'exam:list','exam:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(83,'exam:practice','exam:practice','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(84,'exam:grade','exam:grade','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(85,'exam:record:list','exam:record:list','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(86,'exam:record:listAll','exam:record:listAll','BUTTON',57,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(87,'log:list','log:list','BUTTON',58,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(88,'log:delete','log:delete','BUTTON',58,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(89,'log:export','log:export','BUTTON',58,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(90,'ai:config','AI配置查看','BUTTON',59,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(91,'ai:config:save','AI配置保存','BUTTON',59,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(92,'ai:grade','AI评分','BUTTON',59,NULL,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(93,'menu:list','菜单列表','BUTTON',37,10,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(94,'menu:add','菜单新增','BUTTON',37,11,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(95,'menu:update','菜单编辑','BUTTON',37,12,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(96,'menu:delete','菜单删除','BUTTON',37,13,1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(97,'learning:progress','学习进度','BUTTON',40,15,1,'2026-08-01 23:11:40','2026-08-01 23:11:40'),(98,'learning:study','学习打卡','BUTTON',40,14,1,'2026-08-01 23:11:40','2026-08-01 23:11:40'),(99,'chapter:delete','章节删除','BUTTON',40,13,1,'2026-08-01 23:11:40','2026-08-01 23:11:40'),(100,'chapter:update','章节编辑','BUTTON',40,12,1,'2026-08-01 23:11:40','2026-08-01 23:11:40'),(101,'chapter:add','章节新增','BUTTON',40,11,1,'2026-08-01 23:11:40','2026-08-01 23:11:40'),(102,'chapter:list','章节列表','BUTTON',40,10,1,'2026-08-01 23:11:40','2026-08-01 23:11:40'),(103,'menu:33','菜单:主机列表','MENU',33,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(104,'menu:35','菜单:用户管理','MENU',35,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(105,'menu:36','菜单:角色管理','MENU',36,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(106,'menu:37','菜单:权限管理','MENU',37,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(107,'menu:38','菜单:组织管理','MENU',38,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(108,'menu:39','菜单:排名','MENU',39,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(109,'menu:40','菜单:学习卡片','MENU',40,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(110,'menu:57','菜单:终端管理','MENU',57,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(111,'menu:58','菜单:操作日志','MENU',58,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(112,'menu:59','菜单:AI配置','MENU',59,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(113,'menu:61','菜单:上机题目管理','MENU',61,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(114,'menu:62','菜单:上机练习','MENU',62,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(115,'menu:63','菜单:练习记录','MENU',63,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(116,'menu:64','菜单:快速命令','MENU',64,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(117,'menu:65','菜单:菜单管理','MENU',65,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(118,'menu:66','菜单:知识点','MENU',66,0,1,'2026-08-02 11:14:52','2026-08-02 11:14:52'),(119,'menu:68','菜单:章节管理','MENU',68,0,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(120,'menu:70','菜单:分析页','MENU',70,0,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(121,'menu:71','菜单:工作台','MENU',71,0,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(124,'watermark:update','watermark:update','BUTTON',0,0,1,'2026-08-05 15:13:15','2026-08-05 15:13:15'),(125,'codegen:list','codegen:list','BUTTON',0,0,1,'2026-08-05 15:13:15','2026-08-05 15:13:15'),(126,'codegen:generate','codegen:generate','BUTTON',0,0,1,'2026-08-05 15:13:15','2026-08-05 15:13:15'),(127,'menu:72','菜单:代码生成','MENU',72,0,1,'2026-08-06 15:21:30','2026-08-06 15:21:30'),(128,'menu:73','菜单:水印管理','MENU',73,0,1,'2026-08-06 15:21:30','2026-08-06 15:21:30'),(129,'menu:74','菜单:学习','MENU',74,0,1,'2026-09-13 10:10:38','2026-09-13 10:10:38');
/*!40000 ALTER TABLE `permission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `practice_command`
--

DROP TABLE IF EXISTS `practice_command`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `practice_command` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `session_id` bigint NOT NULL COMMENT '会话ID',
  `seq` int NOT NULL COMMENT '命令序号',
  `content` text COMMENT '命令内容',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_pc_session` (`session_id`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='练习命令';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `practice_command`
--

LOCK TABLES `practice_command` WRITE;
/*!40000 ALTER TABLE `practice_command` DISABLE KEYS */;
INSERT INTO `practice_command` VALUES (1,20,1,'pwd','2026-09-13 21:24:39'),(2,20,2,'ls','2026-09-13 21:24:40'),(3,20,3,'mk','2026-09-13 21:24:44'),(4,21,1,'[200~mkdir -p ~/iot-lab/sensor ~/iot-lab/gateway/config ~/iot-lab/logs \\         ~/iot-lab/backup ~/iot-lab/reports \\         ~/iot-lab/tmp/compress ~/iot-lab/tmp/extract[201~','2026-09-13 21:25:13'),(5,21,2,'[200~# ========== 第三册（第七~十部分）实验准备：可重复执行 ==========# 1. 目录（沿用第 1、2 册的 ~/iot-lab 并扩展）mkdir -p ~/iot-lab/sensor ~/iot-lab/gateway/config ~/iot-lab/logs \\         ~/iot-lab/backup ~/iot-lab/reports \\         ~/iot-lab/tmp/compress ~/iot-lab/tmp/extract# 2. 设备状态清单（第七、八部分 cat / wc / grep 演示用：6 行 24 词 194 字节）cat > ~/iot-lab/sensor/sensor_status.txt <<\'EOF\'sensor status report: 2026-09-06GW-01 online temp=26.1 rssi=-65GW-03 offline temp=25.9 rssi=-71GW-02 online temp=26.2 rssi=-66GW-04 online temp=26.1 rssi=-64GW-05 online temp=26.3 rssi=-68EOF# 3. 网关事件日志（60 行：INFO 25 行 + WARN 20 行 + ERROR 15 行，行号即生成顺序）devs=(GW-01 GW-02 GW-03 GW-04 GW-05): > ~/iot-lab/logs/gateway_events.logfor i in $(seq 1 25); do  echo \"2026-09-06 08:00:$(printf \'%02d\' $i) INFO   ${devs[$(( (i-1) % 5 ))]} data received temp=26.$(printf \'%02d\' $i)\" >> ~/iot-lab/logs/gateway_events.logdonefor i in $(seq 1 20); do  echo \"2026-09-06 09:00:$(printf \'%02d\' $i) WARN   ${devs[$(( (i-1) % 5 ))]} rssi below threshold\" >> ~/iot-lab/logs/gateway_events.logdonefor i in $(seq 1 15); do  echo \"2026-09-06 10:00:$(printf \'%02d\' $i) ERROR  ${devs[$(( (i-1) % 5 ))]} heartbeat lost\" >> ~/iot-lab/logs/gateway_events.logdone# 4. 压缩与查看演示用的小文件、含制表符的文件、以及\"目录靶子\"echo \"GW-01 config snapshot v1\" > ~/iot-lab/tmp/compress/g.txtprintf \'GW-01\\t26.5\\n\' > ~/iot-lab/tmp/compress/tab.txtmkdir -p ~/iot-lab/tmp/compress/adirecho \"gzip cannot compress a directory\" > ~/iot-lab/tmp/compress/adir/note.txt# 5. 压缩率对比用的\"大文件\"（约 25 KB，内容高度重复）yes \"2026-09-06 08:00:00 dev=GW-01 temp=26.01C rssi=-65dBm vbat=3.3V\" | head -400 > ~/iot-lab/logs/bigdata_20260901.log# 6. 确认cd ~/iot-labwc sensor/sensor_status.txtwc -l logs/gateway_events.logls -R tmp/compress[201~','2026-09-13 21:25:27'),(6,21,3,'[A','2026-09-13 21:25:55'),(7,21,4,'[A','2026-09-13 21:25:56');
/*!40000 ALTER TABLE `practice_command` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `practice_session`
--

DROP TABLE IF EXISTS `practice_session`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `practice_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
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
) ENGINE=InnoDB AUTO_INCREMENT=25 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='练习会话';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `practice_session`
--

LOCK TABLES `practice_session` WRITE;
/*!40000 ALTER TABLE `practice_session` DISABLE KEYS */;
INSERT INTO `practice_session` VALUES (1,1,1,'2026-08-03 13:21:24','2026-08-03 13:21:24',-1,0,60,'SCORED','v1','2026-08-03 13:21:24','2026-08-03 13:21:24'),(2,1,1,'2026-08-03 13:21:31','2026-08-03 13:21:31',0,0,60,'SCORED','v1','2026-08-03 13:21:31','2026-08-03 13:21:31'),(3,1,1,'2026-08-03 13:21:48','2026-08-03 13:21:48',0,0,60,'SCORED','v1','2026-08-03 13:21:48','2026-08-03 13:21:48'),(4,1,1,'2026-08-03 13:22:01','2026-08-03 13:22:01',-1,0,60,'SCORED','v1','2026-08-03 13:22:01','2026-08-03 13:22:01'),(5,1,1,'2026-08-03 13:28:48','2026-08-03 13:28:48',0,0,60,'SCORED','v1','2026-08-03 13:28:48','2026-08-03 13:28:48'),(6,1,1,'2026-08-03 13:29:49','2026-08-03 13:29:59',10,0,60,'SCORED','v1','2026-08-03 13:29:49','2026-08-03 13:29:59'),(7,1,1,'2026-08-03 13:29:49','2026-08-03 13:30:00',10,0,60,'SCORED','v1','2026-08-03 13:29:49','2026-08-03 13:30:00'),(8,1,1,'2026-08-03 14:17:17','2026-08-03 14:17:27',10,0,60,'SCORED','v1','2026-08-03 14:17:17','2026-08-03 14:17:27'),(9,1,1,'2026-08-05 01:52:52','2026-08-05 01:53:02',9,0,60,'SCORED','v1','2026-08-05 01:52:52','2026-08-05 01:53:02'),(10,1,1,'2026-08-05 01:59:22','2026-08-05 01:59:32',10,0,60,'SCORED','v1','2026-08-05 01:59:22','2026-08-05 01:59:32'),(11,1,1,'2026-08-05 02:00:11','2026-08-05 02:00:11',0,0,60,'SCORED','v1','2026-08-05 02:00:11','2026-08-05 02:00:11'),(12,1,1,'2026-08-05 02:00:12','2026-08-05 02:00:13',0,0,60,'SCORED','v1','2026-08-05 02:00:12','2026-08-05 02:00:13'),(13,1,1,'2026-08-05 02:00:14','2026-08-05 02:00:16',1,0,60,'SCORED','v1','2026-08-05 02:00:14','2026-08-05 02:00:16'),(14,1,1,'2026-08-05 02:00:17','2026-08-05 02:00:19',1,0,60,'SCORED','v1','2026-08-05 02:00:17','2026-08-05 02:00:19'),(15,1,1,'2026-08-05 02:00:20','2026-08-05 02:00:23',2,0,60,'SCORED','v1','2026-08-05 02:00:20','2026-08-05 02:00:23'),(16,1,1,'2026-08-05 02:00:25','2026-08-05 02:10:56',630,0,80,'SCORED','v1','2026-08-05 02:00:25','2026-08-05 02:10:56'),(17,1,1,'2026-08-05 02:18:04','2026-08-05 02:18:14',10,0,60,'SCORED','v1','2026-08-05 02:18:04','2026-08-05 02:18:14'),(18,1,1,'2026-08-05 02:30:25','2026-08-05 02:30:36',10,0,60,'SCORED','v1','2026-08-05 02:30:25','2026-08-05 02:30:36'),(19,1,1,'2026-09-13 09:46:40','2026-09-13 09:46:50',10,0,60,'SCORED','v1','2026-09-13 09:46:40','2026-09-13 09:46:50'),(20,474,2,'2026-09-13 21:24:36','2026-09-13 21:24:49',12,3,66,'SCORED','v1','2026-09-13 21:24:36','2026-09-13 21:24:49'),(21,474,2,'2026-09-13 21:24:51','2026-09-13 21:29:45',294,4,77,'SCORED','v1','2026-09-13 21:24:51','2026-09-13 21:29:45'),(22,1,1,'2026-09-13 21:38:55','2026-09-13 21:39:05',10,0,60,'SCORED','v1','2026-09-13 21:38:55','2026-09-13 21:39:05'),(23,1,1,'2026-09-13 21:39:29','2026-09-13 21:40:11',42,0,61,'SCORED','v1','2026-09-13 21:39:29','2026-09-13 21:40:11'),(24,1,1,'2026-09-15 01:59:44','2026-09-15 01:59:54',10,0,60,'SCORED','v1','2026-09-15 01:59:44','2026-09-15 01:59:54');
/*!40000 ALTER TABLE `practice_session` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `quick_command`
--

DROP TABLE IF EXISTS `quick_command`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `quick_command` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `group_id` bigint NOT NULL COMMENT '所属分组ID（FK→quick_command_group）',
  `name` varchar(128) NOT NULL COMMENT '命令名称',
  `content` text NOT NULL COMMENT '命令内容（可多行）',
  `sort` int DEFAULT NULL COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_qc_group_name` (`group_id`,`name`),
  KEY `idx_qc_group` (`group_id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='快速命令';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `quick_command`
--

LOCK TABLES `quick_command` WRITE;
/*!40000 ALTER TABLE `quick_command` DISABLE KEYS */;
INSERT INTO `quick_command` VALUES (1,1,'3','3',0,1,'2026-08-01 15:12:51','2026-08-01 15:12:51'),(2,1,'55','355',0,1,'2026-08-01 15:13:03','2026-08-01 15:13:07'),(3,1,'22','22',0,1,'2026-08-03 08:51:16','2026-08-03 08:51:16'),(4,1,'11','23',0,1,'2026-08-03 10:42:20','2026-08-03 10:42:20'),(5,2,'22','2',0,1,'2026-08-04 14:40:02','2026-08-04 14:40:02');
/*!40000 ALTER TABLE `quick_command` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `quick_command_group`
--

DROP TABLE IF EXISTS `quick_command_group`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `quick_command_group` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL COMMENT '创建者用户ID（多租户隔离）',
  `name` varchar(128) NOT NULL COMMENT '分组名称（本模块内唯一）',
  `description` varchar(255) DEFAULT NULL COMMENT '描述',
  `sort` int DEFAULT NULL COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_qcg_name` (`name`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='快速命令分组（扁平，与主机分组独立）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `quick_command_group`
--

LOCK TABLES `quick_command_group` WRITE;
/*!40000 ALTER TABLE `quick_command_group` DISABLE KEYS */;
INSERT INTO `quick_command_group` VALUES (1,1,'22233',NULL,0,1,'2026-08-01 15:12:39','2026-08-01 15:12:45'),(2,1,'11','11',0,1,'2026-08-03 13:28:43','2026-08-03 13:28:43');
/*!40000 ALTER TABLE `quick_command_group` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `role`
--

DROP TABLE IF EXISTS `role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(64) NOT NULL COMMENT '角色名称',
  `code` varchar(64) NOT NULL COMMENT '角色编码（唯一）',
  `description` varchar(255) DEFAULT NULL COMMENT '角色描述',
  `status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '状态：1启用 0禁用',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`code`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `role`
--

LOCK TABLES `role` WRITE;
/*!40000 ALTER TABLE `role` DISABLE KEYS */;
INSERT INTO `role` VALUES (1,'超级管理员','super-admin','系统内置超级管理员，拥有全部权限',1,'2025-01-01 00:00:00','2025-01-01 00:00:00'),(3,'学生','student','学生',1,'2026-08-04 14:38:58','2026-09-13 20:45:40');
/*!40000 ALTER TABLE `role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `role_permission`
--

DROP TABLE IF EXISTS `role_permission`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `role_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '角色-权限关联ID',
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `permission_id` bigint NOT NULL COMMENT '权限ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`permission_id`),
  KEY `idx_rp_perm` (`permission_id`)
) ENGINE=InnoDB AUTO_INCREMENT=648 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色-权限关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `role_permission`
--

LOCK TABLES `role_permission` WRITE;
/*!40000 ALTER TABLE `role_permission` DISABLE KEYS */;
INSERT INTO `role_permission` VALUES (1,1,1),(2,1,2),(3,1,3),(4,1,4),(7,1,5),(8,1,6),(9,1,7),(10,1,8),(11,1,9),(15,1,10),(16,1,11),(17,1,12),(18,1,13),(19,1,14),(21,1,15),(22,1,16),(23,1,17),(24,1,18),(35,1,19),(38,1,20),(39,1,21),(40,1,22),(41,1,23),(42,1,24),(43,1,25),(44,1,26),(45,1,27),(5,1,28),(30,1,29),(31,1,30),(32,1,31),(33,1,32),(6,1,41),(12,1,42),(20,1,43),(25,1,44),(34,1,45),(46,1,46),(47,1,47),(36,1,48),(13,1,49),(14,1,50),(37,1,51),(48,1,57),(49,1,58),(50,1,59),(51,1,60),(52,1,61),(53,1,62),(54,1,63),(55,1,64),(56,1,65),(57,1,66),(58,1,67),(59,1,68),(60,1,69),(61,1,70),(62,1,71),(63,1,72),(64,1,73),(65,1,74),(66,1,75),(67,1,76),(68,1,77),(69,1,78),(70,1,79),(71,1,80),(72,1,81),(73,1,82),(74,1,83),(75,1,84),(76,1,85),(77,1,86),(78,1,87),(79,1,88),(80,1,89),(81,1,90),(82,1,91),(83,1,92),(26,1,93),(27,1,94),(28,1,95),(29,1,96),(135,1,97),(136,1,98),(129,1,99),(131,1,100),(128,1,101),(130,1,102),(137,1,103),(138,1,104),(139,1,105),(140,1,106),(141,1,107),(142,1,108),(143,1,109),(144,1,110),(145,1,111),(146,1,112),(147,1,113),(148,1,114),(149,1,115),(150,1,116),(151,1,117),(152,1,118),(153,1,119),(154,1,120),(155,1,121),(157,1,124),(158,1,125),(159,1,126),(160,1,127),(161,1,128),(165,1,129),(595,3,1),(596,3,2),(597,3,3),(598,3,4),(599,3,19),(600,3,20),(601,3,24),(602,3,28),(603,3,41),(604,3,48),(605,3,51),(606,3,57),(607,3,58),(608,3,59),(609,3,60),(610,3,61),(611,3,62),(612,3,63),(613,3,64),(614,3,65),(615,3,66),(616,3,67),(617,3,68),(618,3,69),(619,3,70),(620,3,71),(621,3,72),(622,3,73),(623,3,74),(624,3,75),(625,3,76),(626,3,77),(627,3,78),(628,3,79),(629,3,80),(630,3,81),(631,3,82),(632,3,83),(633,3,84),(634,3,85),(635,3,86),(636,3,97),(637,3,98),(638,3,103),(639,3,108),(640,3,110),(641,3,114),(642,3,115),(643,3,116),(644,3,120),(645,3,121),(646,3,124),(647,3,129);
/*!40000 ALTER TABLE `role_permission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_ai_config`
--

DROP TABLE IF EXISTS `sys_ai_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_ai_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `provider` varchar(64) NOT NULL COMMENT '大模型提供商标识（openai/hunyuan/ollama/custom）',
  `base_url` varchar(512) NOT NULL COMMENT 'API Base URL',
  `api_key_enc` varchar(512) NOT NULL COMMENT 'API Key（AES-256-GCM 加密存储）',
  `model_name` varchar(128) NOT NULL COMMENT '模型名称（如 gpt-4o/hunyuan-pro/llama3:8b）',
  `timeout_seconds` int DEFAULT '60' COMMENT 'API请求超时秒数(10-300)',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI配置（系统全局单行配置）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_ai_config`
--

LOCK TABLES `sys_ai_config` WRITE;
/*!40000 ALTER TABLE `sys_ai_config` DISABLE KEYS */;
/*!40000 ALTER TABLE `sys_ai_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_menu`
--

DROP TABLE IF EXISTS `sys_menu`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_menu` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `module_name` varchar(64) DEFAULT NULL COMMENT '模块名称（仅 parent_id=0 的模块节点填写）',
  `module_icon` varchar(64) DEFAULT NULL COMMENT '模块图标组件名（如 SettingOutlined，仅模块节点填写）',
  `menu_name` varchar(64) DEFAULT NULL COMMENT '菜单名称（仅 parent_id>0 的菜单节点填写）',
  `menu_path` varchar(256) DEFAULT NULL COMMENT '菜单路由路径（如 /system/user，仅菜单节点填写）',
  `component` varchar(256) DEFAULT NULL COMMENT '前端组件路径(相对views/)',
  `parent_id` bigint DEFAULT NULL COMMENT '父节点ID，NULL=根模块，自关联FK→sys_menu.id',
  `sort` int NOT NULL DEFAULT '0' COMMENT '排序号（同级内从小到大排列）',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用，0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_menu_parent` (`parent_id`),
  KEY `idx_menu_sort` (`parent_id`,`sort`),
  CONSTRAINT `fk_menu_parent` FOREIGN KEY (`parent_id`) REFERENCES `sys_menu` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=75 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜单管理（模块→菜单两级树）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_menu`
--

LOCK TABLES `sys_menu` WRITE;
/*!40000 ALTER TABLE `sys_menu` DISABLE KEYS */;
INSERT INTO `sys_menu` VALUES (33,NULL,NULL,'主机列表','/hosts','shellforge/host/list',52,10,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(35,NULL,NULL,'用户管理','/system/user','system/user/index',53,31,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(36,NULL,NULL,'角色管理','/system/role','system/role/index',53,32,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(37,NULL,NULL,'权限管理','/system/permission','system/permission/index',53,33,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(38,NULL,NULL,'组织管理','/system/organization','system/organization/index',53,34,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(39,'上机练习',NULL,'排名','/rank','system/rank/index',55,40,1,'2025-01-01 00:00:00','2026-08-03 21:23:20'),(40,NULL,NULL,'学习卡片','/cards','system/card/index',54,50,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(52,'主机管理','lucide:server','主机管理',NULL,'BasicLayout',NULL,13,1,'2025-01-01 00:00:00','2026-08-03 21:24:58'),(53,'系统管理','lucide:settings','系统管理',NULL,'BasicLayout',NULL,30,1,'2025-01-01 00:00:00','2026-08-03 21:24:58'),(54,'学习卡片','lucide:book-open','学习卡片',NULL,'BasicLayout',NULL,10,1,'2025-01-01 00:00:00','2026-08-03 21:24:58'),(55,'排名','lucide:trophy','排名',NULL,'BasicLayout',NULL,11,1,'2025-01-01 00:00:00','2026-08-03 21:24:58'),(56,'终端管理','lucide:terminal','终端管理',NULL,'BasicLayout',NULL,22,1,'2025-01-01 00:00:00','2026-08-03 21:24:58'),(57,NULL,NULL,'终端管理','/terminal-manage','shellforge/terminal-manage/index',56,12,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(58,NULL,NULL,'操作日志','/system/operation-log','shellforge/operation-log/index',53,35,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(59,NULL,NULL,'AI配置','/system/ai-config','shellforge/ai-config/index',53,36,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(60,'上机练习','lucide:play-circle',NULL,NULL,'BasicLayout',NULL,12,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(61,NULL,NULL,'上机题目管理','/exam/questions','shellforge/exam-question/index',60,10,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(62,NULL,NULL,'上机练习','/exam/list','shellforge/exam-list/index',60,20,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(63,NULL,NULL,'练习记录','/exam/records','shellforge/exam-record/index',60,30,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(64,NULL,NULL,'快速命令','/hosts/quick-command','shellforge/quick-command/index',52,20,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(65,NULL,NULL,'菜单管理','/system/menu','system/menu/index',53,37,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(66,NULL,NULL,'知识点','/cards/knowledge-points','system/knowledge-point/index',54,60,1,'2025-01-01 00:00:00','2026-08-02 21:22:32'),(67,'章节管理','lucide:layers',NULL,NULL,'BasicLayout',NULL,51,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(68,NULL,NULL,'章节管理','/chapters','system/chapter/index',67,10,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(69,'Dashboard','lucide:dashboard',NULL,NULL,'BasicLayout',NULL,1,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(70,NULL,NULL,'分析页','/dashboard/analytics','dashboard/analytics/index',69,10,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(71,NULL,NULL,'工作台','/dashboard/workspace','dashboard/workspace/index',69,20,1,'2026-08-02 13:22:33','2026-08-02 13:22:33'),(72,NULL,NULL,'代码生成','/system/code-gen','system/code-gen/index',53,60,1,'2026-08-05 07:22:43','2026-08-05 07:24:30'),(73,NULL,NULL,'水印管理','/system/watermark','system/watermark/index',53,57,1,'2026-08-05 07:24:19','2026-08-05 07:24:26'),(74,NULL,NULL,'学习','/cards/study','system/card/study',54,55,1,'2026-09-13 10:10:38','2026-09-13 10:10:38');
/*!40000 ALTER TABLE `sys_menu` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_operation_log`
--

DROP TABLE IF EXISTS `sys_operation_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_operation_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `oper_user` varchar(128) NOT NULL COMMENT '操作人ID（与 user.id 软关联，非FK）',
  `username` varchar(64) DEFAULT NULL COMMENT '操作用户名（冗余存储，避免每次查询联表）',
  `oper_path` varchar(255) NOT NULL COMMENT '请求路径（如 /api/hosts）',
  `oper_type` varchar(32) NOT NULL COMMENT '操作类型：QUERY/ADD/UPDATE/DELETE/LOGIN/EXPORT/ONLINE/OFFLINE/OTHER',
  `oper_time` datetime NOT NULL COMMENT '操作时间（精确到秒）',
  `oper_ip` varchar(64) DEFAULT NULL COMMENT '操作IP（支持IPv6）',
  `user_agent` varchar(512) DEFAULT NULL COMMENT '浏览器User-Agent',
  `request_method` varchar(10) DEFAULT NULL COMMENT '请求方法：GET/POST/PUT/DELETE',
  `response_status` int DEFAULT NULL COMMENT 'HTTP响应状态码（200/400/401/403/500）',
  `duration_ms` int DEFAULT NULL COMMENT '接口执行耗时（毫秒）',
  `oper_param` text COMMENT '请求参数摘要（截断至500字符，敏感字段已脱敏）',
  `created_at` datetime NOT NULL COMMENT '记录创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_ol_oper_time` (`oper_time`),
  KEY `idx_ol_oper_user` (`oper_user`),
  KEY `idx_ol_username` (`username`),
  KEY `idx_ol_oper_type` (`oper_type`),
  KEY `idx_ol_oper_path` (`oper_path`)
) ENGINE=InnoDB AUTO_INCREMENT=60 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统操作日志（V6新增，append-only，无updated_at）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_operation_log`
--

LOCK TABLES `sys_operation_log` WRITE;
/*!40000 ALTER TABLE `sys_operation_log` DISABLE KEYS */;
INSERT INTO `sys_operation_log` VALUES (1,'1','admin','命令分组','ADD','2026-08-01 15:12:39','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,13,'{\"name\":\"22\",\"description\":null,\"sort\":0,\"status\":1}','2026-08-01 15:12:39'),(2,'1','admin','命令分组','UPDATE','2026-08-01 15:12:42','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,12,'1, {\"name\":\"222\",\"description\":null,\"sort\":0,\"status\":1}','2026-08-01 15:12:42'),(3,'1','admin','命令分组','UPDATE','2026-08-01 15:12:45','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,11,'1, {\"name\":\"22233\",\"description\":null,\"sort\":0,\"status\":1}','2026-08-01 15:12:45'),(4,'1','admin','快速命令','ADD','2026-08-01 15:12:51','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,13,'{\"groupId\":1,\"name\":\"3\",\"content\":\"3\",\"sort\":0,\"status\":1}','2026-08-01 15:12:51'),(5,'1','admin','快速命令','ADD','2026-08-01 15:13:03','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,9,'{\"groupId\":1,\"name\":\"55\",\"content\":\"3\",\"sort\":0,\"status\":1}','2026-08-01 15:13:03'),(6,'1','admin','快速命令','UPDATE','2026-08-01 15:13:07','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,12,'2, {\"groupId\":1,\"name\":\"55\",\"content\":\"355\",\"sort\":0,\"status\":1}','2026-08-01 15:13:07'),(7,'1','admin','上机题目','ADD','2026-08-01 15:13:18','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,19,'{\"title\":\"\",\"name\":\"55\",\"referenceAnswer\":\"\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":false,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null}','2026-08-01 15:13:18'),(8,'1','admin','上机题目','ADD','2026-08-01 15:13:24','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,11,'{\"title\":\"\",\"name\":\"55\",\"referenceAnswer\":\"\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":true,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null}','2026-08-01 15:13:24'),(9,'1','admin','上机题目','ADD','2026-08-03 08:50:57','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,20,'{\"title\":\"``\",\"name\":\"`\",\"referenceAnswer\":\"11\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":false,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null,\"chapterId\":null}','2026-08-03 08:50:57'),(10,'1','admin','快速命令','ADD','2026-08-03 08:51:16','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,9,'{\"groupId\":1,\"name\":\"22\",\"content\":\"22\",\"sort\":0,\"status\":1}','2026-08-03 08:51:16'),(11,'1','admin','快速命令','ADD','2026-08-03 10:42:20','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,19,'{\"groupId\":1,\"name\":\"11\",\"content\":\"23\",\"sort\":0,\"status\":1}','2026-08-03 10:42:20'),(12,'1','admin','主机管理','ADD','2026-08-03 13:21:19','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,36,'{\"name\":\"1\",\"ip\":\"127.0.0.1\",\"port\":22,\"username\":\"11\",\"authType\":\"PASSWORD\",\"password\":\"***\",\"privateKey\":\"***\",\"passphrase\":\"***\",\"enabled\":true,\"groupId\":null}','2026-08-03 13:21:19'),(13,'1','admin','命令分组','ADD','2026-08-03 13:28:43','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,17,'{\"name\":\"11\",\"description\":\"11\",\"sort\":0,\"status\":1}','2026-08-03 13:28:43'),(14,'1','admin','主机管理','UPDATE','2026-08-03 13:29:47','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,77,'1, {\"name\":\"虚拟机1\",\"ip\":\"192.168.189.132\",\"port\":22,\"username\":\"root\",\"authType\":\"PASSWORD\",\"password\":\"***\",\"privateKey\":\"***\",\"passphrase\":\"***\",\"enabled\":true,\"groupId\":null}','2026-08-03 13:29:47'),(15,'1','admin','用户管理','ADD','2026-08-04 10:18:57','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,99,'{\"username\":\"12522\",\"nickname\":null,\"password\":\"***\",\"status\":1,\"email\":null,\"phone\":null,\"orgId\":null}','2026-08-04 10:18:57'),(16,'1','admin','角色管理','ADD','2026-08-04 10:19:11','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,16,'{\"name\":\"2222\",\"code\":\"222\",\"description\":null,\"status\":1}','2026-08-04 10:19:11'),(17,'1','admin','角色管理','UPDATE','2026-08-04 10:59:23','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,35,'2, {\"name\":\"2222\",\"code\":\"222\",\"description\":\"11\",\"status\":1}','2026-08-04 10:59:23'),(18,'1','admin','角色管理','DELETE','2026-08-04 10:59:28','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','DELETE',200,11,'2','2026-08-04 10:59:28'),(19,'1','admin','用户管理','ADD','2026-08-04 14:38:49','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,136,'{\"username\":\"22\",\"nickname\":\"22\",\"password\":\"***\",\"status\":1,\"email\":null,\"phone\":null,\"orgId\":null}','2026-08-04 14:38:49'),(20,'1','admin','角色管理','ADD','2026-08-04 14:38:58','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,15,'{\"name\":\"22\",\"code\":\"22\",\"description\":\"2\",\"status\":1}','2026-08-04 14:38:58'),(21,'1','admin','权限管理','ADD','2026-08-04 14:39:09','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,19,'{\"code\":\"22:@2\",\"name\":\"2\",\"type\":\"BUTTON\",\"menuId\":70,\"sort\":0,\"status\":1}','2026-08-04 14:39:09'),(22,'1','admin','权限管理','UPDATE','2026-08-04 14:39:14','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,18,'122, {\"code\":\"22:@2\",\"name\":\"2\",\"menuId\":null,\"sort\":0,\"status\":1}','2026-08-04 14:39:14'),(23,'1','admin','权限管理','UPDATE','2026-08-04 14:39:21','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,15,'122, {\"code\":\"22:@2\",\"name\":\"2\",\"menuId\":null,\"sort\":0,\"status\":1}','2026-08-04 14:39:21'),(24,'1','admin','权限管理','DELETE','2026-08-04 14:39:24','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','DELETE',200,14,'122','2026-08-04 14:39:24'),(25,'1','admin','快速命令','ADD','2026-08-04 14:40:02','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','POST',200,17,'{\"groupId\":2,\"name\":\"22\",\"content\":\"2\",\"sort\":0,\"status\":1}','2026-08-04 14:40:02'),(26,'1','admin','上机题目','UPDATE','2026-08-05 02:08:01','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36','PUT',200,45,'2, {\"title\":\"11\",\"name\":\"55\",\"referenceAnswer\":\"111\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":true,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null,\"chapterId\":4}','2026-08-05 02:08:01'),(27,'1','admin','菜单管理','ADD','2026-08-05 07:22:43','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36','POST',200,33,'{\"moduleName\":null,\"moduleIcon\":null,\"menuName\":\"代码生成\",\"menuPath\":\"/system/code-gen\",\"component\":\"system/code-gen/index\",\"parentId\":53,\"sort\":0,\"status\":1,\"nodeTypeValid\":true}','2026-08-05 07:22:43'),(28,'1','admin','菜单管理','ADD','2026-08-05 07:24:19','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36','POST',200,18,'{\"moduleName\":null,\"moduleIcon\":null,\"menuName\":\"水印管理\",\"menuPath\":\"/system/watermark\",\"component\":\"system/watermark/index\",\"parentId\":53,\"sort\":7,\"status\":1,\"nodeTypeValid\":true}','2026-08-05 07:24:19'),(29,'1','admin','菜单管理','UPDATE','2026-08-05 07:24:26','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36','PUT',200,22,'73, {\"moduleName\":null,\"moduleIcon\":null,\"menuName\":\"水印管理\",\"menuPath\":\"/system/watermark\",\"component\":\"system/watermark/index\",\"sort\":57,\"status\":1}','2026-08-05 07:24:26'),(30,'1','admin','菜单管理','UPDATE','2026-08-05 07:24:30','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36','PUT',200,18,'72, {\"moduleName\":null,\"moduleIcon\":null,\"menuName\":\"代码生成\",\"menuPath\":\"/system/code-gen\",\"component\":\"system/code-gen/index\",\"sort\":60,\"status\":1}','2026-08-05 07:24:30'),(31,'1','admin','上机题目','ONLINE','2026-08-05 12:56:24','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36 Edg/151.0.0.0','PUT',200,20,'1','2026-08-05 12:56:24'),(32,'1','admin','上机题目','OFFLINE','2026-08-05 12:56:25','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36 Edg/151.0.0.0','PUT',200,9,'1','2026-08-05 12:56:25'),(33,'1','admin','上机题目','ONLINE','2026-08-05 13:35:31','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36 Edg/151.0.0.0','PUT',200,12,'1','2026-08-05 13:35:31'),(34,'1','admin','上机题目','OFFLINE','2026-08-05 13:35:33','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36 Edg/151.0.0.0','PUT',200,9,'1','2026-08-05 13:35:33'),(35,'1','admin','上机题目','OFFLINE','2026-08-05 13:35:35','172.18.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36 Edg/151.0.0.0','PUT',200,21,'2','2026-08-05 13:35:35'),(36,'1','admin','角色管理','UPDATE','2026-08-07 03:44:55','172.19.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36','POST',200,43,'3, {\"permissionIds\":[92,91,90]}','2026-08-07 03:44:55'),(49,'1','admin','角色管理','UPDATE','2026-09-13 20:45:40','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','PUT',200,17,'3, {\"name\":\"学生\",\"code\":\"student\",\"description\":\"学生\",\"status\":1}','2026-09-13 20:45:40'),(50,'474','250903Z0742','主机管理','ADD','2026-09-13 21:24:33','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','POST',200,98,'{\"name\":\"1\",\"ip\":\"192.168.189.128\",\"port\":22,\"username\":\"250903Z172\",\"authType\":\"PASSWORD\",\"password\":\"***\",\"privateKey\":\"***\",\"passphrase\":\"***\",\"enabled\":true,\"groupId\":null}','2026-09-13 21:24:33'),(51,'1','admin','上机题目','UPDATE','2026-09-13 21:37:57','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','PUT',200,36,'1, {\"title\":\"![image.png](/uploads/202609/9c54a72ad1c74f3bb9ce0f95999b39b5.png)\\n1\\n2\\n2\\n3\",\"name\":\"998\",\"referenceAnswer\":\"9898\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":false,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null,\"chapterId\":null}','2026-09-13 21:37:57'),(52,'1','admin','上机题目','UPDATE','2026-09-13 21:38:08','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','PUT',200,20,'1, {\"title\":\"![image.png](/uploads/202609/9c54a72ad1c74f3bb9ce0f95999b39b5.png)\\n1\\n2\\n2\\n3\",\"name\":\"998\",\"referenceAnswer\":\"9898\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":false,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null,\"chapterId\":4}','2026-09-13 21:38:08'),(53,'1','admin','主机管理','UPDATE','2026-09-13 21:39:26','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','PUT',200,25,'1, {\"name\":\"虚拟机1\",\"ip\":\"192.168.189.128\",\"port\":22,\"username\":\"root\",\"authType\":\"PASSWORD\",\"password\":\"***\",\"privateKey\":\"***\",\"passphrase\":\"***\",\"enabled\":true,\"groupId\":null}','2026-09-13 21:39:26'),(54,'1','admin','上机题目','UPDATE','2026-09-13 21:39:39','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','PUT',200,22,'1, {\"title\":\"![image.png](/uploads/202609/9c54a72ad1c74f3bb9ce0f95999b39b5.png)\\n1\\n2\\n2\\n3\",\"name\":\"998\",\"referenceAnswer\":\"9898\",\"difficulty\":\"EASY\",\"score\":10,\"suggestedDuration\":null,\"isOnline\":true,\"visibleScope\":\"PUBLIC\",\"orgIds\":null,\"recommendedGroupId\":null,\"chapterId\":4}','2026-09-13 21:39:39'),(55,'1','admin','角色管理','UPDATE','2026-09-13 21:45:18','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','POST',200,197,'3, {\"permissionIds\":[1,2,3,4,19,28,41,48,51,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79,80,81,82,83,84,85,86,87,88,89,103,108,110,111,114,115,116,120,121,129,98,97,20,24,128,124]}','2026-09-13 21:45:18'),(56,'1','admin','角色管理','UPDATE','2026-09-13 21:46:52','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','POST',200,161,'3, {\"permissionIds\":[1,2,3,4,19,20,24,28,41,48,51,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79,80,81,82,83,84,85,86,87,88,89,97,98,103,108,110,111,114,115,116,120,121,124,129]}','2026-09-13 21:46:52'),(57,'1','admin','用户管理','ADD','2026-09-13 21:54:30','0:0:0:0:0:0:0:1','Python-urllib/3.13','POST',200,127,'{\"username\":\"pwtest\",\"nickname\":\"改密测试\",\"password\":\"***\",\"status\":1,\"email\":null,\"phone\":null,\"orgId\":null}','2026-09-13 21:54:30'),(58,'1','admin','用户管理','DELETE','2026-09-13 21:54:31','0:0:0:0:0:0:0:1','Python-urllib/3.13','DELETE',200,23,'482','2026-09-13 21:54:31'),(59,'1','admin','角色管理','UPDATE','2026-09-13 22:14:07','0:0:0:0:0:0:0:1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36','POST',200,131,'3, {\"permissionIds\":[1,2,3,4,19,20,24,28,41,48,51,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79,80,81,82,83,84,85,86,97,98,103,108,110,114,115,116,120,121,124,129]}','2026-09-13 22:14:07');
/*!40000 ALTER TABLE `sys_operation_log` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_watermark_config`
--

DROP TABLE IF EXISTS `sys_watermark_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_watermark_config` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '配置ID（固定=1，全局单行）',
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否启用：1启用 0禁用',
  `content` varchar(255) NOT NULL DEFAULT 'ShellForge' COMMENT '水印文本内容',
  `font_color` varchar(64) NOT NULL DEFAULT 'rgba(0,0,0,0.12)' COMMENT '文字颜色(rgba)',
  `font_size` varchar(16) NOT NULL DEFAULT '16px' COMMENT '字号(带px)',
  `rows` int NOT NULL DEFAULT '2' COMMENT '水印行数',
  `rotate` int NOT NULL DEFAULT '30' COMMENT '旋转角度: 0/30/-30/90',
  `global_alpha` decimal(3,2) NOT NULL DEFAULT '0.25' COMMENT '不透明度 0-1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='水印全局配置（单行）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_watermark_config`
--

LOCK TABLES `sys_watermark_config` WRITE;
/*!40000 ALTER TABLE `sys_watermark_config` DISABLE KEYS */;
INSERT INTO `sys_watermark_config` VALUES (1,1,'ShellForge','rgba(187, 25, 25, 0.12)','29px',4,30,0.95,'2026-08-05 15:13:15','2026-08-05 07:33:05');
/*!40000 ALTER TABLE `sys_watermark_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `user`
--

DROP TABLE IF EXISTS `user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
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
  `org_id` bigint DEFAULT NULL COMMENT '所属组织ID（软关联 organization.id，允许为空）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_username` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=483 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `user`
--

LOCK TABLES `user` WRITE;
/*!40000 ALTER TABLE `user` DISABLE KEYS */;
INSERT INTO `user` VALUES (1,'admin','管理员','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-15 02:45:04',0,'2025-01-01 00:00:00','2026-09-15 02:45:04',NULL,NULL),(4,'zhangsan',NULL,'$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(204,'250903Z0201','焦浩洋','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 21:36:49',0,'2026-09-13 10:58:22','2026-09-13 21:36:49',NULL,9),(205,'250903Z0202','张靖轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(206,'250903Z0203','杨若溪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(207,'250903Z0204','温博怡','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(208,'250903Z0205','边家玉','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(209,'250903Z0206','刘飞阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(210,'250903Z0207','曹雨润','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(211,'250903Z0208','周家骏','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(212,'250903Z0209','霍雨苗','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(213,'250903Z0210','郑亚权','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(214,'250903Z0211','林子盛','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(215,'250903Z0212','江宜哲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(216,'250903Z0214','魏宇彤','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(217,'250903Z0216','王世方','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(218,'250903Z0217','王昱凯','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(219,'250903Z0218','李佳续','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(220,'250903Z0219','孙佳瑶','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(221,'250903Z0220','刘典','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(222,'250903Z0221','刘英霖','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(223,'250903Z0222','杜欣羽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(224,'250903Z0223','牛萁','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(225,'250903Z0224','刘帅','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(226,'250903Z0225','张慧研','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(227,'250903Z0226','王雨琪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(228,'250903Z0227','朱奥艺','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(229,'250903Z0228','杨璐琦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(230,'250903Z0229','段家乐','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(231,'250903Z0230','张子轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(232,'250903Z0231','李美珊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(233,'250903Z0232','耿雨硕','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(234,'250903Z0233','孟祥卉','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(235,'250903Z0234','郭鑫磊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(236,'250903Z0235','王美茹','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(237,'250903Z0236','齐金烁','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(238,'250903Z0237','刘若楠','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(239,'250903Z0238','尹佳旺','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(240,'250903Z0239','冯瑶鑫','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(241,'250903Z0240','袁佳欢','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(242,'250903Z0241','苏伊德','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(243,'250903Z0242','赵志阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(244,'250903Z0243','张亚超','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(245,'250903Z0244','王佳亮','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(246,'250903Z0245','周欣蕊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(247,'250903Z0246','郝殊霄','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(248,'250903Z0247','贾楚璇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(249,'250903Z0248','胡乐乐','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(250,'250903Z0249','席冰涵','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(251,'250903Z0250','黄亿鑫','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,9),(252,'250903Z0301','贾松浩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(253,'250903Z0302','翟嘉豪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(254,'250903Z0304','马泽钰','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(255,'250903Z0305','王嘉婧','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(256,'250903Z0306','薛佳雨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(257,'250903Z0307','郭子皓','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(258,'250903Z0309','王小云','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(259,'250903Z0310','任梦桐','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(260,'250903Z0311','刘文婷','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(261,'250903Z0312','刘知昊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(262,'250903Z0313','张天许','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(263,'250903Z0314','李洪云','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(264,'250903Z0315','张治衡','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(265,'250903Z0316','李卓凡','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(266,'250903Z0317','郝光博','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(267,'250903Z0318','江宇阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(268,'250903Z0319','周怡男','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(269,'250903Z0320','许帆','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(270,'250903Z0321','许思宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(271,'250903Z0322','李少康','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(272,'250903Z0323','聂佳馨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(273,'250903Z0324','刘欣燕','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(274,'250903Z0325','杜杭诺','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(275,'250903Z0326','陈一宁','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(276,'250903Z0327','李嘉文','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(277,'250903Z0328','孔子超','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(278,'250903Z0329','董子晴','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(279,'250903Z0330','张梓桐','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(280,'250903Z0331','赵天硕','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(281,'250903Z0332','李姗珊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(282,'250903Z0333','张丽佩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(283,'250903Z0334','罗邦华','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(284,'250903Z0335','赵薇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(285,'250903Z0336','赵志豪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(286,'250903Z0337','侯书明','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(287,'250903Z0338','王晓康','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(288,'250903Z0339','尹泽宝','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(289,'250903Z0340','滑欣蕊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(290,'250903Z0341','任佳慧','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(291,'250903Z0342','孔天怡','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(292,'250903Z0343','杨小澳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(293,'250903Z0344','朴建宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(294,'250903Z0345','郭涵召','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(295,'250903Z0346','裴文丽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(296,'250903Z0347','马丝雨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(297,'250903Z0348','王紫萱','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(298,'250903Z0349','梁凯轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(299,'250903Z0350','王稼祥','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,10),(300,'250903Z0401','王紫泰','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(301,'250903Z0402','程方圆','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(302,'250903Z0403','周雪莹','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(303,'250903Z0404','李思谕','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(304,'250903Z0406','孔紫莹','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(305,'250903Z0407','马东旭','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(306,'250903Z0408','步怀璟','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(307,'250903Z0409','刘文静','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(308,'250903Z0410','李佳依','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(309,'250903Z0411','李晶乐','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(310,'250903Z0412','郭金阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(311,'250903Z0413','杜佳仪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(312,'250903Z0414','杜钰嘉','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(313,'250903Z0415','郭镇瑜','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(314,'250903Z0416','都伟博','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(315,'250903Z0417','范青哲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(316,'250903Z0418','李梓航','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(317,'250903Z0419','郭雅杰','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(318,'250903Z0420','曹洪硕','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(319,'250903Z0421','褚沁宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(320,'250903Z0422','纪凯尚','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(321,'250903Z0424','李宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(322,'250903Z0425','张子航','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(323,'250903Z0427','楚胜涵','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(324,'250903Z0428','赵敬轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(325,'250903Z0430','雷凯翔','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(326,'250903Z0431','芦一晴','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(327,'250903Z0432','高凯玥','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(328,'250903Z0433','陈祥堃','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(329,'250903Z0434','王思言','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(330,'250903Z0435','王梓旭','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(331,'250903Z0436','李月','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(332,'250903Z0437','杨浩宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(333,'250903Z0438','巴晨义','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(334,'250903Z0439','王智轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(335,'250903Z0440','王子佳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(336,'250903Z0441','张傲莹','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(337,'250903Z0442','常通','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(338,'250903Z0443','马羽畅','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(339,'250903Z0444','翟东旭','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(340,'250903Z0446','李晓坤','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(341,'250903Z0447','杨晨曦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(342,'250903Z0448','王佳欣','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(343,'250903Z0449','石寒雨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(344,'250903Z0450','肖鸣曦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,7),(345,'250903Z0501','赵浩文','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(346,'250903Z0502','崔奥淙','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(347,'250903Z0503','姜海铭','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(348,'250903Z0504','郝紫柔','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(349,'250903Z0507','刘航宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(350,'250903Z0508','蔡瑶','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(351,'250903Z0509','谢宏博','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(352,'250903Z0510','张哲昊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(353,'250903Z0511','尤子涵','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(354,'250903Z0512','马晨曦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(355,'250903Z0513','苑熙哲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(356,'250903Z0515','卢锦瑞','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(357,'250903Z0516','曹照崇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(358,'250903Z0517','尹运涵','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(359,'250903Z0518','李亚儒','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(360,'250903Z0520','杨雨特','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(361,'250903Z0521','袁佳浩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(362,'250903Z0522','张轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(363,'250903Z0523','赵子蕊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(364,'250903Z0524','郭梦阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(365,'250903Z0526','张子康','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(366,'250903Z0527','程钰涵','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(367,'250903Z0528','王硕麟','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(368,'250903Z0529','席如冰','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(369,'250903Z0530','刘丹齐','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(370,'250903Z0531','刘安梦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(371,'250903Z0532','于思甜','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(372,'250903Z0533','李燊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(373,'250903Z0534','张嘉琪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(374,'250903Z0535','田昊哲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(375,'250903Z0536','王灏森','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(376,'250903Z0537','夏天奇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(377,'250903Z0538','李卓航','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(378,'250903Z0540','倪博文','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(379,'250903Z0541','乔袁慧','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(380,'250903Z0542','郭家睿','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(381,'250903Z0543','刘梦佳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(382,'250903Z0544','张旭','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(383,'250903Z0545','郭奕漩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(384,'250903Z0546','江少杰','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(385,'250903Z0547','赵紫瑞','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(386,'250903Z0548','张晶','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(387,'250903Z0549','李欣泽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(388,'250903Z0550','李兆军','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,8),(389,'250903Z0601','武宝毅','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(390,'250903Z0602','刘奕鑫','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(391,'250903Z0603','孙沂康','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(392,'250903Z0604','陈亚轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(393,'250903Z0605','李沐芊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(394,'250903Z0606','赵涵雪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(395,'250903Z0607','申璐瑶','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(396,'250903Z0608','任文敬','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(397,'250903Z0609','姚晗诺','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(398,'250903Z0610','谢思寒','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(399,'250903Z0611','侯佳蕾','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(400,'250903Z0612','陈雅澍','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(401,'250903Z0613','孙一航','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(402,'250903Z0614','李佳旺','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(403,'250903Z0615','吕嘉刘博','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(404,'250903Z0616','王佳宝','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(405,'250903Z0617','及枢岳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(406,'250903Z0618','郭佳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(407,'250903Z0620','孙绍博','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(408,'250903Z0621','常家旗','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(409,'250903Z0622','申鑫泽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(410,'250903Z0623','徐梦欣','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(411,'250903Z0624','郝凯旋','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(412,'250903Z0625','张连悦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(413,'250903Z0626','李天成','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(414,'250903Z0627','刘紫曼','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(415,'250903Z0628','杜牧炎','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(416,'250903Z0629','田诗畅','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(417,'250903Z0630','李若瑄','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(418,'250903Z0631','李鑫雨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(419,'250903Z0632','于沛冉','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(420,'250903Z0633','赵子惠','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(421,'250903Z0634','高纪楠','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(422,'250903Z0635','张逸凡','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(423,'250903Z0636','赵泽媛','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(424,'250903Z0637','刘泽豪','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(425,'250903Z0638','赵哲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(426,'250903Z0639','程天宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(427,'250903Z0640','张艺莲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(428,'250903Z0641','郭宇轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(429,'250903Z0642','刘佳伟','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(430,'250903Z0643','李晓钰','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(431,'250903Z0644','王嘉泽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(432,'250903Z0645','刘晓倩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(433,'250903Z0646','倪文志','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(434,'250903Z0647','尚康晴怡','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(435,'250903Z0649','任坤','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(436,'250903Z0650','陈炫昊','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,11),(437,'250903Z0701','刘盛洋','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(438,'250903Z0702','冯顺','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(439,'250903Z0703','刘允泽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(440,'250903Z0705','唐亚培','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(441,'250903Z0706','杨馨悦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(442,'250903Z0707','何冰雨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(443,'250903Z0708','张佳微','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(444,'250903Z0710','赵帅康','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(445,'250903Z0711','耿可欣','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(446,'250903Z0712','李承澳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(447,'250903Z0713','吴梦佳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(448,'250903Z0714','郝健鼎','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(449,'250903Z0715','李梦晨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(450,'250903Z0716','沈建儒','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(451,'250903Z0717','张皓','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(452,'250903Z0720','张曜轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(453,'250903Z0721','李朝洋','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(454,'250903Z0722','李梦林','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(455,'250903Z0723','李万盈','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(456,'250903Z0724','王黎群','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(457,'250903Z0725','刘自益','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(458,'250903Z0726','贾雨静','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(459,'250903Z0727','王鑫垚','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(460,'250903Z0728','周义轩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(461,'250903Z0729','郭欣悦','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(462,'250903Z0730','韩子烨','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(463,'250903Z0731','王爽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(464,'250903Z0732','左晨琳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(465,'250903Z0733','王奥佳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(466,'250903Z0734','李家帅','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(467,'250903Z0735','任泽','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 21:27:45',0,'2026-09-13 10:58:22','2026-09-13 21:27:45',NULL,12),(468,'250903Z0736','张钰含','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(469,'250903Z0737','葛瑞柳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(470,'250903Z0738','苏彦珲','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(471,'250903Z0739','裴梓克','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(472,'250903Z0740','郭明宇','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(473,'250903Z0741','刘畅','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(474,'250903Z0742','曹子浩','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 21:23:55',0,'2026-09-13 10:58:22','2026-09-13 21:23:55',NULL,12),(475,'250903Z0743','张仕阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(476,'250903Z0744','刘林娜','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 22:13:01',0,'2026-09-13 10:58:22','2026-09-13 22:13:01',NULL,12),(477,'250903Z0745','肖重阳','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(478,'250903Z0746','刘子嘉','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(479,'250903Z0747','林佳敏','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 20:33:37',0,'2026-09-13 10:58:22','2026-09-13 20:33:37',NULL,12),(480,'250903Z0748','王壮','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 21:45:41',0,'2026-09-13 10:58:22','2026-09-13 21:45:41',NULL,12),(481,'250903Z0749','袁聪颖','$2a$10$i8xFFTDL0fyxWKJqtjpApuodWZrkapHl.mcjEKMaK9hyZUW/gTUn.',1,NULL,NULL,'2026-09-13 21:43:59',0,'2026-09-13 10:58:22','2026-09-13 21:43:59',NULL,12);
/*!40000 ALTER TABLE `user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `user_role`
--

DROP TABLE IF EXISTS `user_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户-角色关联ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `role_id` bigint NOT NULL COMMENT '角色ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`),
  KEY `idx_user_role_role` (`role_id`)
) ENGINE=InnoDB AUTO_INCREMENT=482 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户-角色关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `user_role`
--

LOCK TABLES `user_role` WRITE;
/*!40000 ALTER TABLE `user_role` DISABLE KEYS */;
INSERT INTO `user_role` VALUES (1,1,1),(3,4,3),(203,204,3),(204,205,3),(205,206,3),(206,207,3),(207,208,3),(208,209,3),(209,210,3),(210,211,3),(211,212,3),(212,213,3),(213,214,3),(214,215,3),(215,216,3),(216,217,3),(217,218,3),(218,219,3),(219,220,3),(220,221,3),(221,222,3),(222,223,3),(223,224,3),(224,225,3),(225,226,3),(226,227,3),(227,228,3),(228,229,3),(229,230,3),(230,231,3),(231,232,3),(232,233,3),(233,234,3),(234,235,3),(235,236,3),(236,237,3),(237,238,3),(238,239,3),(239,240,3),(240,241,3),(241,242,3),(242,243,3),(243,244,3),(244,245,3),(245,246,3),(246,247,3),(247,248,3),(248,249,3),(249,250,3),(250,251,3),(251,252,3),(252,253,3),(253,254,3),(254,255,3),(255,256,3),(256,257,3),(257,258,3),(258,259,3),(259,260,3),(260,261,3),(261,262,3),(262,263,3),(263,264,3),(264,265,3),(265,266,3),(266,267,3),(267,268,3),(268,269,3),(269,270,3),(270,271,3),(271,272,3),(272,273,3),(273,274,3),(274,275,3),(275,276,3),(276,277,3),(277,278,3),(278,279,3),(279,280,3),(280,281,3),(281,282,3),(282,283,3),(283,284,3),(284,285,3),(285,286,3),(286,287,3),(287,288,3),(288,289,3),(289,290,3),(290,291,3),(291,292,3),(292,293,3),(293,294,3),(294,295,3),(295,296,3),(296,297,3),(297,298,3),(298,299,3),(299,300,3),(300,301,3),(301,302,3),(302,303,3),(303,304,3),(304,305,3),(305,306,3),(306,307,3),(307,308,3),(308,309,3),(309,310,3),(310,311,3),(311,312,3),(312,313,3),(313,314,3),(314,315,3),(315,316,3),(316,317,3),(317,318,3),(318,319,3),(319,320,3),(320,321,3),(321,322,3),(322,323,3),(323,324,3),(324,325,3),(325,326,3),(326,327,3),(327,328,3),(328,329,3),(329,330,3),(330,331,3),(331,332,3),(332,333,3),(333,334,3),(334,335,3),(335,336,3),(336,337,3),(337,338,3),(338,339,3),(339,340,3),(340,341,3),(341,342,3),(342,343,3),(343,344,3),(344,345,3),(345,346,3),(346,347,3),(347,348,3),(348,349,3),(349,350,3),(350,351,3),(351,352,3),(352,353,3),(353,354,3),(354,355,3),(355,356,3),(356,357,3),(357,358,3),(358,359,3),(359,360,3),(360,361,3),(361,362,3),(362,363,3),(363,364,3),(364,365,3),(365,366,3),(366,367,3),(367,368,3),(368,369,3),(369,370,3),(370,371,3),(371,372,3),(372,373,3),(373,374,3),(374,375,3),(375,376,3),(376,377,3),(377,378,3),(378,379,3),(379,380,3),(380,381,3),(381,382,3),(382,383,3),(383,384,3),(384,385,3),(385,386,3),(386,387,3),(387,388,3),(388,389,3),(389,390,3),(390,391,3),(391,392,3),(392,393,3),(393,394,3),(394,395,3),(395,396,3),(396,397,3),(397,398,3),(398,399,3),(399,400,3),(400,401,3),(401,402,3),(402,403,3),(403,404,3),(404,405,3),(405,406,3),(406,407,3),(407,408,3),(408,409,3),(409,410,3),(410,411,3),(411,412,3),(412,413,3),(413,414,3),(414,415,3),(415,416,3),(416,417,3),(417,418,3),(418,419,3),(419,420,3),(420,421,3),(421,422,3),(422,423,3),(423,424,3),(424,425,3),(425,426,3),(426,427,3),(427,428,3),(428,429,3),(429,430,3),(430,431,3),(431,432,3),(432,433,3),(433,434,3),(434,435,3),(435,436,3),(436,437,3),(437,438,3),(438,439,3),(439,440,3),(440,441,3),(441,442,3),(442,443,3),(443,444,3),(444,445,3),(445,446,3),(446,447,3),(447,448,3),(448,449,3),(449,450,3),(450,451,3),(451,452,3),(452,453,3),(453,454,3),(454,455,3),(455,456,3),(456,457,3),(457,458,3),(458,459,3),(459,460,3),(460,461,3),(461,462,3),(462,463,3),(463,464,3),(464,465,3),(465,466,3),(466,467,3),(467,468,3),(468,469,3),(469,470,3),(470,471,3),(471,472,3),(472,473,3),(473,474,3),(474,475,3),(475,476,3),(476,477,3),(477,478,3),(478,479,3),(479,480,3),(480,481,3);
/*!40000 ALTER TABLE `user_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping events for database 'shellforge'
--

--
-- Dumping routines for database 'shellforge'
--
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-09-15 11:06:50
