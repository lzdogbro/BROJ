-- 在线偏好独立保存，避免通用用户资料接口暴露隐身设置。
CREATE TABLE IF NOT EXISTS user_presence_setting (
  uid varchar(32) NOT NULL,
  preference varchar(16) NOT NULL DEFAULT 'online',
  PRIMARY KEY (uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
