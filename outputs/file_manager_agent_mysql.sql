-- ============================================================================
-- 智能文件管家 Agent - 后端 MySQL 数据库初始化脚本
-- 适用版本：MySQL 8.0+
-- 数据库名：file_manager_agent
-- 字符集：utf8mb4
--
-- 使用方式：
--   mysql -u root -p < file_manager_agent_mysql.sql
--
-- 安全边界：
--   1. 本数据库只保存固定账号、会话摘要、调用额度和安全审计记录。
--   2. 手机文件索引、收藏、备注、回收站记录保存在 Android Room 中。
--   3. 禁止保存用户文件内容、完整文件列表和用户自带的 DeepSeek API Key。
--   4. password_hash 必须是 BCrypt 哈希，refresh_token 只保存 SHA-256 哈希。
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+08:00';

-- ----------------------------------------------------------------------------
-- 一、创建并选择数据库
-- ----------------------------------------------------------------------------

CREATE DATABASE IF NOT EXISTS file_manager_agent
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE file_manager_agent;

-- ----------------------------------------------------------------------------
-- 二、应用用户表
--
-- 用途：保存少量预先创建的固定测试账号。
-- 注意：本项目第一版不提供用户自主注册功能。
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户主键',
    username VARCHAR(64) NOT NULL COMMENT '登录账号，必须唯一',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希，禁止保存明文密码',
    display_name VARCHAR(64) NOT NULL COMMENT '用户显示名称',
    role VARCHAR(32) NOT NULL DEFAULT 'USER' COMMENT '账号角色，第一版使用 USER 或 TESTER',
    enabled BOOLEAN NOT NULL DEFAULT TRUE COMMENT '账号是否启用：1启用，0禁用',
    daily_request_limit INT UNSIGNED NOT NULL DEFAULT 100 COMMENT '每天允许调用 Agent 的最大次数',
    failed_login_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    locked_until DATETIME(3) NULL COMMENT '账号锁定截止时间，NULL表示未锁定',
    last_login_at DATETIME(3) NULL COMMENT '最近一次成功登录时间',
    password_changed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最近一次密码修改时间',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '账号创建时间',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '账号最后更新时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_app_user_username (username),
    KEY idx_app_user_enabled (enabled),
    KEY idx_app_user_locked_until (locked_until),

    CONSTRAINT chk_app_user_daily_limit
        CHECK (daily_request_limit <= 100000),
    CONSTRAINT chk_app_user_role
        CHECK (role IN ('USER', 'TESTER'))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='固定测试账号表';

-- ----------------------------------------------------------------------------
-- 三、刷新令牌表
--
-- 用途：支持 Access Token + Refresh Token 登录体系。
-- 安全要求：token_hash 保存 Refresh Token 的 SHA-256，不保存原始令牌。
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS refresh_token (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '刷新令牌记录主键',
    user_id BIGINT UNSIGNED NOT NULL COMMENT '令牌所属用户ID',
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'Refresh Token 的 SHA-256 十六进制哈希',
    device_id_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '可选的设备标识哈希，不保存原始设备标识',
    expires_at DATETIME(3) NOT NULL COMMENT '令牌过期时间',
    revoked_at DATETIME(3) NULL COMMENT '令牌撤销时间，NULL表示尚未撤销',
    last_used_at DATETIME(3) NULL COMMENT '令牌最近使用时间',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '令牌创建时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_refresh_token_hash (token_hash),
    KEY idx_refresh_token_user (user_id),
    KEY idx_refresh_token_expires (expires_at),
    KEY idx_refresh_token_user_active (user_id, revoked_at, expires_at),

    CONSTRAINT fk_refresh_token_user
        FOREIGN KEY (user_id) REFERENCES app_user(id)
        ON UPDATE RESTRICT
        ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='登录刷新令牌哈希表';

-- ----------------------------------------------------------------------------
-- 四、Agent 每日用量汇总表
--
-- 用途：按账号和日期汇总请求次数与 Token 用量，用于每日额度判断。
-- 一名用户每天只能有一条汇总记录。
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS agent_daily_usage (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '每日用量记录主键',
    user_id BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
    usage_date DATE NOT NULL COMMENT '统计日期，按后端业务时区计算',
    request_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日Agent请求次数',
    success_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日成功请求次数',
    failure_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日失败请求次数',
    input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日模型输入Token数量',
    output_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日模型输出Token数量',
    last_requested_at DATETIME(3) NULL COMMENT '当日最近一次请求时间',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '记录创建时间',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '记录最后更新时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_usage_user_date (user_id, usage_date),
    KEY idx_agent_usage_date (usage_date),

    CONSTRAINT fk_agent_usage_user
        FOREIGN KEY (user_id) REFERENCES app_user(id)
        ON UPDATE RESTRICT
        ON DELETE CASCADE,
    CONSTRAINT chk_agent_usage_result_count
        CHECK (success_count + failure_count <= request_count)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='账号每日Agent调用用量汇总表';

-- ----------------------------------------------------------------------------
-- 五、Agent 请求审计表
--
-- 用途：记录一次Agent调用的状态、耗时和Token用量，便于排错和额度审计。
-- 隐私要求：不保存用户命令正文、文件名、文件路径、文件内容和API Key。
-- 访客自带Key模式没有后端用户ID，因此 user_id 允许为 NULL。
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS agent_request_audit (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'Agent请求审计主键',
    request_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '请求UUID，用于链路追踪',
    user_id BIGINT UNSIGNED NULL COMMENT '登录用户ID；访客自带Key模式为NULL',
    auth_mode VARCHAR(32) NOT NULL COMMENT '认证模式：ACCOUNT或BYOK',
    action_type VARCHAR(64) NULL COMMENT '结构化动作类型，如SEARCH、MOVE_PLAN、CLEANUP_PLAN',
    model_name VARCHAR(100) NOT NULL COMMENT '实际调用的模型配置名称',
    success BOOLEAN NOT NULL COMMENT '请求是否成功：1成功，0失败',
    http_status SMALLINT UNSIGNED NULL COMMENT '对外响应HTTP状态码',
    input_tokens INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '本次输入Token数量',
    output_tokens INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '本次输出Token数量',
    latency_ms INT UNSIGNED NULL COMMENT '请求总耗时，单位毫秒',
    error_code VARCHAR(64) NULL COMMENT '脱敏后的错误代码，不保存完整异常或密钥',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '请求发生时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_request_id (request_id),
    KEY idx_agent_request_user_time (user_id, created_at),
    KEY idx_agent_request_success_time (success, created_at),
    KEY idx_agent_request_auth_mode_time (auth_mode, created_at),

    CONSTRAINT fk_agent_request_user
        FOREIGN KEY (user_id) REFERENCES app_user(id)
        ON UPDATE RESTRICT
        ON DELETE SET NULL,
    CONSTRAINT chk_agent_request_auth_mode
        CHECK (auth_mode IN ('ACCOUNT', 'BYOK'))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Agent请求脱敏审计表';

-- ----------------------------------------------------------------------------
-- 六、登录审计表
--
-- 用途：记录登录成功、失败和锁定情况，辅助发现密码爆破行为。
-- 注意：client_ip 可以保存代理处理后的地址；不得记录请求密码。
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS login_audit (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '登录审计记录主键',
    username VARCHAR(64) NOT NULL COMMENT '尝试登录的账号名',
    user_id BIGINT UNSIGNED NULL COMMENT '匹配到的用户ID；未知账号时为NULL',
    success BOOLEAN NOT NULL COMMENT '是否登录成功：1成功，0失败',
    failure_reason VARCHAR(100) NULL COMMENT '脱敏失败原因，如BAD_CREDENTIALS或ACCOUNT_LOCKED',
    client_ip VARCHAR(64) NULL COMMENT '客户端IP或代理解析后的IP',
    device_id_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '可选设备标识SHA-256',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '登录发生时间',

    PRIMARY KEY (id),
    KEY idx_login_audit_username_time (username, created_at),
    KEY idx_login_audit_user_time (user_id, created_at),
    KEY idx_login_audit_success_time (success, created_at),

    CONSTRAINT fk_login_audit_user
        FOREIGN KEY (user_id) REFERENCES app_user(id)
        ON UPDATE RESTRICT
        ON DELETE SET NULL
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='登录安全审计表';

-- ----------------------------------------------------------------------------
-- 七、创建数据库专用账号（可选，需要管理员权限）
--
-- 使用前请：
--   1. 将 CHANGE_ME_STRONG_PASSWORD 替换为高强度随机密码。
--   2. 删除每行开头的两个减号和空格以取消注释。
--   3. 生产环境应将 localhost 替换为后端服务器的固定内网地址，禁止使用 %。
-- ----------------------------------------------------------------------------

-- CREATE USER IF NOT EXISTS 'file_agent'@'localhost'
--     IDENTIFIED BY 'CHANGE_ME_STRONG_PASSWORD';
--
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
-- ON file_manager_agent.*
-- TO 'file_agent'@'localhost';
--
-- FLUSH PRIVILEGES;

-- ----------------------------------------------------------------------------
-- 八、固定测试账号初始化示例（默认不执行）
--
-- 先在后端使用 BCryptPasswordEncoder 生成密码哈希，然后替换下方占位内容。
-- 禁止把明文密码直接写进本文件。
-- ----------------------------------------------------------------------------

-- INSERT INTO app_user
--     (username, password_hash, display_name, role, daily_request_limit)
-- VALUES
--     ('admin_test', 'REPLACE_WITH_BCRYPT_HASH', '测试账号一', 'TESTER', 200),
--     ('user_test_01', 'REPLACE_WITH_BCRYPT_HASH', '测试账号二', 'TESTER', 100),
--     ('user_test_02', 'REPLACE_WITH_BCRYPT_HASH', '测试账号三', 'TESTER', 100);

-- ----------------------------------------------------------------------------
-- 九、建表结果检查
-- ----------------------------------------------------------------------------

SHOW TABLES;

SELECT
    TABLE_NAME AS table_name,
    TABLE_COMMENT AS table_comment
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = 'file_manager_agent'
ORDER BY TABLE_NAME;

-- ============================================================================
-- 初始化脚本结束
-- ============================================================================
