-- 手机号（找回密码/绑定），可为空；唯一索引保证一个手机号只绑定一个账号。
-- 幂等：先查 information_schema，再决定是否执行 ALTER，重复执行安全。
SET @add_phone := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE user_info ADD COLUMN phone VARCHAR(20) NULL DEFAULT NULL',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_info' AND COLUMN_NAME = 'phone');
PREPARE stmt_phone FROM @add_phone;
EXECUTE stmt_phone;
DEALLOCATE PREPARE stmt_phone;

SET @add_phone_idx := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE user_info ADD UNIQUE KEY uk_user_phone (phone)',
    'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_info' AND INDEX_NAME = 'uk_user_phone');
PREPARE stmt_phone_idx FROM @add_phone_idx;
EXECUTE stmt_phone_idx;
DEALLOCATE PREPARE stmt_phone_idx;
