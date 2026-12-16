-- OmniRoute Relational Schema Reference (PostgreSQL / SQLite compatible)
-- Mirrors the live Firebase Free Tier Firestore collection structure:
--   /users/{userId}
--   /users/{userId}/providers/{providerId}
--   /users/{userId}/combos/{comboId}
--   /users/{userId}/telemetryLogs/{logId}

CREATE TABLE IF NOT EXISTS users (
  user_id             VARCHAR(128) PRIMARY KEY,
  display_name        VARCHAR(100) NOT NULL,
  email               VARCHAR(200),
  active_combo_id     VARCHAR(128) NOT NULL DEFAULT 'combo-free-waterfall',
  compression_enabled BOOLEAN      NOT NULL DEFAULT TRUE,
  simulate_429        BOOLEAN      NOT NULL DEFAULT FALSE,
  created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS providers (
  user_id             VARCHAR(128) NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  provider_id         VARCHAR(128) NOT NULL,
  name                VARCHAR(100) NOT NULL,
  category            VARCHAR(32)  NOT NULL CHECK (category IN ('FREE_TIER', 'COMMERCIAL', 'OPEN_SOURCE', 'LOCAL')),
  description         VARCHAR(300) NOT NULL DEFAULT '',
  configured          BOOLEAN      NOT NULL DEFAULT FALSE,
  key_mask            VARCHAR(64)  NOT NULL DEFAULT '',
  circuit_state       VARCHAR(16)  NOT NULL DEFAULT 'CLOSED' CHECK (circuit_state IN ('CLOSED', 'HALF_OPEN', 'OPEN')),
  latency_ms              INTEGER      NOT NULL DEFAULT 150 CHECK (latency_ms >= 0 AND latency_ms <= 60000),
  free_tokens_quota       VARCHAR(100) NOT NULL DEFAULT '',
  rpm_limit               INTEGER      NOT NULL DEFAULT 60 CHECK (rpm_limit >= 1 AND rpm_limit <= 100000),
  tpm_limit               INTEGER      NOT NULL DEFAULT 500000 CHECK (tpm_limit >= 1000 AND tpm_limit <= 100000000),
  daily_token_cap         INTEGER      NOT NULL DEFAULT 5000000 CHECK (daily_token_cap >= 10000 AND daily_token_cap <= 1000000000),
  burst_threshold_percent INTEGER      NOT NULL DEFAULT 85 CHECK (burst_threshold_percent >= 50 AND burst_threshold_percent <= 100),
  created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, provider_id)
);

CREATE TABLE IF NOT EXISTS combos (
  combo_id            VARCHAR(128) PRIMARY KEY,
  user_id             VARCHAR(128) NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  name                VARCHAR(120) NOT NULL,
  description         VARCHAR(300) NOT NULL DEFAULT '',
  strategy            VARCHAR(64)  NOT NULL DEFAULT 'PRIORITY',
  targets_json        TEXT         NOT NULL,
  retry_count         INTEGER      NOT NULL DEFAULT 3 CHECK (retry_count >= 0 AND retry_count <= 10),
  timeout_ms          INTEGER      NOT NULL DEFAULT 15000 CHECK (timeout_ms >= 1000 AND timeout_ms <= 120000),
  default_combo       BOOLEAN      NOT NULL DEFAULT FALSE,
  created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_combos_user_id ON combos (user_id);

CREATE TABLE IF NOT EXISTS telemetry_logs (
  log_id              VARCHAR(128) PRIMARY KEY,
  user_id             VARCHAR(128) NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  endpoint            VARCHAR(128) NOT NULL,
  model               VARCHAR(128) NOT NULL,
  provider            VARCHAR(100) NOT NULL,
  strategy            VARCHAR(64)  NOT NULL,
  status_code         INTEGER      NOT NULL CHECK (status_code >= 100 AND status_code <= 599),
  latency_ms          INTEGER      NOT NULL CHECK (latency_ms >= 0),
  prompt_tokens       INTEGER      NOT NULL DEFAULT 0,
  completion_tokens   INTEGER      NOT NULL DEFAULT 0,
  saved_tokens        INTEGER      NOT NULL DEFAULT 0,
  circuit_breaker     VARCHAR(16)  NOT NULL CHECK (circuit_breaker IN ('CLOSED', 'HALF_OPEN', 'OPEN')),
  fallback_triggered  BOOLEAN      NOT NULL DEFAULT FALSE,
  client_agent        VARCHAR(100) NOT NULL,
  created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_telemetry_user_created ON telemetry_logs (user_id, created_at DESC);
