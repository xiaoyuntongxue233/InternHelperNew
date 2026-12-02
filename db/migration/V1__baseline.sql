-- Flyway baseline：从 intern_helper 现有库导出的 10 张表结构（不含数据）
-- 已有库首次启动用 baseline-on-migrate 将本版本标记为已应用，不会重复建表
CREATE TABLE `ai_usage` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`cache_hit_tokens` int(11) DEFAULT NULL,
`completion_tokens` int(11) DEFAULT NULL,
`cost_cny` decimal(12,4) NOT NULL,
`created_at` datetime(6) NOT NULL,
`job_id` bigint(20) DEFAULT NULL,
`mode` varchar(16) NOT NULL,
`prompt_tokens` int(11) DEFAULT NULL,
`prompt_version` varchar(16) DEFAULT NULL,
`template_id` varchar(32) DEFAULT NULL,
`user_key` varchar(64) NOT NULL,
PRIMARY KEY (`id`),
KEY `idx_usage_user_mode` (`user_key`,`mode`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `app_setting` (
`setting_key` varchar(64) NOT NULL,
`setting_value` varchar(1024) DEFAULT NULL,
`updated_at` datetime(6) NOT NULL,
PRIMARY KEY (`setting_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `application_record` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`company` varchar(128) NOT NULL,
`fail_reason` varchar(255) DEFAULT NULL,
`job_id` bigint(20) DEFAULT NULL,
`message` varchar(2000) DEFAULT NULL,
`sent_at` datetime(6) NOT NULL,
`success` bit(1) NOT NULL,
`title` varchar(255) DEFAULT NULL,
PRIMARY KEY (`id`),
KEY `idx_record_sent_at` (`sent_at`),
KEY `idx_record_company` (`company`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `candidate_profile` (
`id` bigint(20) NOT NULL,
`ai_agent_ok` bit(1) DEFAULT NULL,
`days_per_week` int(11) DEFAULT NULL,
`degree` varchar(255) DEFAULT NULL,
`evidence` varchar(2000) DEFAULT NULL,
`grade` varchar(255) DEFAULT NULL,
`major` varchar(255) DEFAULT NULL,
`max_len` int(11) DEFAULT NULL,
`max_months` int(11) DEFAULT NULL,
`min_len` int(11) DEFAULT NULL,
`min_months` int(11) DEFAULT NULL,
`name` varchar(255) DEFAULT NULL,
`school_full` varchar(255) DEFAULT NULL,
`school_short` varchar(255) DEFAULT NULL,
`skills` varchar(255) DEFAULT NULL,
`start_from` varchar(255) DEFAULT NULL,
`style` varchar(255) DEFAULT NULL,
PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `greeting_rule` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`created_at` datetime(6) NOT NULL,
`direction` varchar(64) DEFAULT NULL,
`enabled` bit(1) NOT NULL,
`pattern` varchar(255) NOT NULL,
`priority` int(11) NOT NULL,
`skill_clause` varchar(255) NOT NULL,
PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `greeting_template` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`code` varchar(32) NOT NULL,
`content` text NOT NULL,
`created_at` datetime(6) NOT NULL,
`enabled` bit(1) NOT NULL,
`name` varchar(64) NOT NULL,
`source` varchar(16) NOT NULL,
`updated_at` datetime(6) NOT NULL,
PRIMARY KEY (`id`),
UNIQUE KEY `uk_greeting_template_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `greeting_version` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`created_at` datetime(6) NOT NULL,
`days` int(11) DEFAULT NULL,
`direction` varchar(255) DEFAULT NULL,
`engine` varchar(255) DEFAULT NULL,
`job_id` bigint(20) NOT NULL,
`message` varchar(2000) NOT NULL,
`months` int(11) DEFAULT NULL,
`source` varchar(255) DEFAULT NULL,
`template_id` varchar(255) DEFAULT NULL,
PRIMARY KEY (`id`),
KEY `idx_gv_job_time` (`job_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `import_batch` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`added` int(11) DEFAULT NULL,
`channel` varchar(16) DEFAULT NULL,
`created_at` datetime(6) NOT NULL,
`received` int(11) DEFAULT NULL,
`skipped` int(11) DEFAULT NULL,
`source` varchar(255) DEFAULT NULL,
`invalid` int(11) DEFAULT NULL,
PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `job` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`city` varchar(32) DEFAULT NULL,
`company` varchar(128) NOT NULL,
`created_at` datetime(6) NOT NULL,
`jd_text` varchar(2000) DEFAULT NULL,
`salary` varchar(64) DEFAULT NULL,
`skills` varchar(512) DEFAULT NULL,
`status` varchar(16) NOT NULL,
`title` varchar(255) NOT NULL,
`updated_at` datetime(6) NOT NULL,
`url` varchar(2048) DEFAULT NULL,
`province` varchar(32) DEFAULT NULL,
`district` varchar(64) DEFAULT NULL,
`raw_location` varchar(128) DEFAULT NULL,
`months` int(11) DEFAULT NULL,
`days` int(11) DEFAULT NULL,
`salary_type` varchar(16) DEFAULT NULL,
`salary_min` int(11) DEFAULT NULL,
`salary_max` int(11) DEFAULT NULL,
`daily_min` int(11) DEFAULT NULL,
`daily_max` int(11) DEFAULT NULL,
`category` varchar(16) DEFAULT 'INTERN',
`deleted` bit(1) NOT NULL,
`title_hash` varchar(32) DEFAULT NULL,
`favorite` bit(1) NOT NULL,
`favorite_at` datetime(6) DEFAULT NULL,
`next_follow_at` date DEFAULT NULL,
`stage` varchar(16) DEFAULT NULL,
PRIMARY KEY (`id`),
UNIQUE KEY `uk_job_title_hash` (`title_hash`),
KEY `idx_job_company` (`company`),
KEY `idx_job_city` (`city`),
KEY `idx_job_prov_city` (`province`,`city`,`id`),
KEY `idx_job_status_id` (`status`,`id`),
KEY `idx_job_region` (`province`,`city`,`district`),
KEY `idx_job_months` (`months`),
KEY `idx_job_days` (`days`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE `job_location` (
`id` bigint(20) NOT NULL AUTO_INCREMENT,
`job_id` bigint(20) NOT NULL,
`province` varchar(32) DEFAULT NULL,
`city` varchar(32) DEFAULT NULL,
`district` varchar(64) DEFAULT NULL,
`sort_order` int(11) NOT NULL DEFAULT '0',
PRIMARY KEY (`id`),
KEY `idx_jl_job` (`job_id`),
KEY `idx_jl_region` (`province`,`city`,`district`),
KEY `idx_jl_city` (`city`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位工作地点（多base）';
