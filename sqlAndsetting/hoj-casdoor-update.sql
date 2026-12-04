-- Explicit issuer + immutable subject mapping. Existing OJ UIDs remain unchanged.
CREATE TABLE IF NOT EXISTS casdoor_identity (
  issuer VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  subject VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  uid VARCHAR(32) NOT NULL,
  gmt_create TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (issuer, subject),
  UNIQUE KEY uq_casdoor_uid (uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
