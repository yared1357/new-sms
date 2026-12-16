CREATE TABLE IF NOT EXISTS user_password_resets (
  user_id BIGINT UNSIGNED PRIMARY KEY,
  code_hash VARCHAR(255) NOT NULL,
  expires_at DATETIME NOT NULL,
  attempts TINYINT UNSIGNED NOT NULL DEFAULT 0,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (created_by) REFERENCES admin_users(id),
  INDEX idx_user_password_reset_expiry (expires_at)
) ENGINE=InnoDB;
