-- ==============================================================================
-- B2-05 SSH/SFTP 统一主机密钥仓库
-- 信任键为 host + port；仅显式管理员接口可写，普通连接只读校验。
-- ==============================================================================
CREATE TABLE IF NOT EXISTS `ssh_known_host` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主机密钥ID',
  `host` varchar(253) NOT NULL COMMENT '规范化主机地址（不含端口）',
  `port` int NOT NULL DEFAULT '22' COMMENT 'SSH端口',
  `algorithm` varchar(64) NOT NULL COMMENT '服务端主机公钥算法',
  `key_base64` text NOT NULL COMMENT '服务端主机公钥 wire format Base64',
  `fingerprint` varchar(64) NOT NULL COMMENT 'SHA256 指纹',
  `registered_at` datetime NOT NULL COMMENT '显式登记时间',
  `registered_by` bigint NOT NULL COMMENT '登记管理员用户ID',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ssh_known_host_endpoint` (`host`, `port`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SSH/SFTP 已信任主机密钥';

-- 独立权限码：主机密钥管理权不自动等同于普通主机编辑权。
-- 未种子化菜单时不影响建表；super-admin 通过既有通配符权限可直接管理。
INSERT IGNORE INTO `permission` (`code`, `name`, `type`, `menu_id`, `sort`, `status`, `created_at`, `updated_at`)
SELECT 'ssh-known-host:list', '主机密钥查询', 'BUTTON', `id`, 20, 1, NOW(), NOW()
FROM `sys_menu` WHERE `menu_path` = '/hosts';

INSERT IGNORE INTO `permission` (`code`, `name`, `type`, `menu_id`, `sort`, `status`, `created_at`, `updated_at`)
SELECT 'ssh-known-host:manage', '主机密钥管理', 'BUTTON', `id`, 21, 1, NOW(), NOW()
FROM `sys_menu` WHERE `menu_path` = '/hosts';
