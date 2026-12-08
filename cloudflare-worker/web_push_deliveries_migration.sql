CREATE TABLE web_push_deliveries_new (
    alert_id TEXT NOT NULL,
    subscription_id TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'RETRYABLE')),
    attempt_count INTEGER NOT NULL DEFAULT 1
        CHECK (attempt_count >= 1),
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (alert_id, subscription_id)
);

INSERT INTO web_push_deliveries_new (
    alert_id,
    subscription_id,
    status,
    attempt_count,
    created_at,
    updated_at
)
SELECT
    alert_id,
    subscription_id,
    status,
    1,
    created_at,
    updated_at
FROM web_push_deliveries;