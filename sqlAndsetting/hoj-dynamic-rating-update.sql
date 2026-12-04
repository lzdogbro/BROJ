/* Dynamic problem rating v1.0.  This migration is additive and does not update judge. */
CREATE TABLE IF NOT EXISTS `problem_dynamic_rating` (
  `pid` bigint(20) unsigned NOT NULL,
  `sample_submissions` int unsigned NOT NULL DEFAULT 0,
  `accepted_submissions` int unsigned NOT NULL DEFAULT 0,
  `solve_rate` decimal(8,6) NOT NULL DEFAULT 0,
  `rating` int unsigned DEFAULT NULL,
  `formula_version` varchar(32) NOT NULL DEFAULT 'v1',
  `calculated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`pid`), KEY `idx_pdr_rating` (`rating`),
  CONSTRAINT `fk_pdr_problem` FOREIGN KEY (`pid`) REFERENCES `problem` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `user_dynamic_rating` (
  `uid` varchar(32) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NOT NULL,
  `solved_count` int unsigned NOT NULL DEFAULT 0,
  `rating` int unsigned NOT NULL DEFAULT 0,
  `calculated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`uid`), KEY `idx_udr_rating` (`rating`),
  CONSTRAINT `fk_udr_user` FOREIGN KEY (`uid`) REFERENCES `user_info` (`uuid`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;

/* Backfill is intentionally separate; run scripts/rebuild-dynamic-rating.sql. */
