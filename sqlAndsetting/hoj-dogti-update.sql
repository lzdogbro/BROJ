-- Dogti owns its business tables; identities reference the shared account by uid.
-- No foreign keys to legacy user tables: installations have different collations.
CREATE TABLE IF NOT EXISTS ti_role (
 uid varchar(32) PRIMARY KEY, role varchar(16) NOT NULL DEFAULT 'USER',
 disabled tinyint NOT NULL DEFAULT 0, updated_by varchar(32), updated_at datetime(3) DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
CREATE TABLE IF NOT EXISTS ti_question (
 id bigint unsigned PRIMARY KEY AUTO_INCREMENT, owner_uid varchar(32) NOT NULL,
 title varchar(200) NOT NULL, type varchar(20) NOT NULL, difficulty varchar(12) NOT NULL,
 content mediumtext NOT NULL, options_json text NOT NULL, answer_json text NOT NULL,
 analysis mediumtext NOT NULL, score decimal(8,2) NOT NULL,
 published tinyint NOT NULL DEFAULT 0, deleted tinyint NOT NULL DEFAULT 0,
 updated_at datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), KEY idx_tiq_owner (owner_uid,deleted), KEY idx_tiq_public (published,deleted,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
CREATE TABLE IF NOT EXISTS ti_set (
 id bigint unsigned PRIMARY KEY AUTO_INCREMENT, owner_uid varchar(32) NOT NULL,
 title varchar(200) NOT NULL, description text NOT NULL, kind varchar(16) NOT NULL,
 published tinyint NOT NULL DEFAULT 0, deleted tinyint NOT NULL DEFAULT 0,
 duration_minutes int NOT NULL DEFAULT 0, starts_at datetime(3), ends_at datetime(3),
 questions_json mediumtext NOT NULL, updated_at datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 KEY idx_tis_owner(owner_uid,deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
CREATE TABLE IF NOT EXISTS ti_set_user (
 set_id bigint unsigned NOT NULL, uid varchar(32) NOT NULL, PRIMARY KEY(set_id,uid), KEY idx_tisu_user(uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
CREATE TABLE IF NOT EXISTS ti_attempt (
 id bigint unsigned PRIMARY KEY AUTO_INCREMENT, uid varchar(32) NOT NULL,
 reviewer_uid varchar(32) NOT NULL, set_id bigint unsigned, title varchar(200) NOT NULL,
 kind varchar(16) NOT NULL, status varchar(16) NOT NULL DEFAULT 'DRAFT',
 questions_json mediumtext NOT NULL, answers_json mediumtext NOT NULL,
 grades_json mediumtext NOT NULL, score decimal(10,2) NOT NULL DEFAULT 0,
 max_score decimal(10,2) NOT NULL, started_at datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 deadline datetime(3), submitted_at datetime(3), updated_at datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 exam_key varchar(80) UNIQUE, KEY idx_tia_user(uid,id), KEY idx_tia_review(reviewer_uid,status), KEY idx_tia_deadline(status,deadline)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
CREATE TABLE IF NOT EXISTS ti_setting (
 id tinyint PRIMARY KEY, settings_json text NOT NULL, updated_by varchar(32), updated_at datetime(3) DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
CREATE TABLE IF NOT EXISTS ti_audit (
 id bigint unsigned PRIMARY KEY AUTO_INCREMENT, actor_uid varchar(32) NOT NULL,
 action varchar(40) NOT NULL, target_id varchar(80) NOT NULL, detail text NOT NULL,
 created_at datetime(3) DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
