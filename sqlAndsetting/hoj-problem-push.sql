CREATE TABLE IF NOT EXISTS problem_push (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  pid BIGINT UNSIGNED NOT NULL,
  operator_uid VARCHAR(32) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL,
  uid VARCHAR(32) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NOT NULL,
  deadline DATETIME NOT NULL,
  status TINYINT NOT NULL DEFAULT 0,
  gmt_create DATETIME NOT NULL,
  gmt_finish DATETIME NULL,
  UNIQUE KEY uk_problem_push_pid_uid (pid, uid),
  KEY idx_problem_push_uid (uid, status),
  KEY idx_problem_push_pid (pid, status),
  CONSTRAINT fk_problem_push_problem FOREIGN KEY (pid) REFERENCES problem(id) ON DELETE CASCADE,
  CONSTRAINT fk_problem_push_user FOREIGN KEY (uid) REFERENCES user_info(uuid) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
