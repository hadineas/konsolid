-- Sink table: one consolidated value per (day, user, metric).
-- The UNIQUE constraint is what makes the Load stage idempotent (ON CONFLICT upsert).
CREATE TABLE IF NOT EXISTS consolidated_metric (
    id          BIGSERIAL PRIMARY KEY,
    day         DATE           NOT NULL,
    user_id     VARCHAR(128)   NOT NULL,
    metric_name VARCHAR(128)   NOT NULL,
    value       NUMERIC(18, 4) NOT NULL,
    source      VARCHAR(16)    NOT NULL,
    CONSTRAINT uq_consolidated UNIQUE (day, user_id, metric_name)
);

CREATE INDEX IF NOT EXISTS idx_consolidated_day ON consolidated_metric (day);

-- Demo "messy" operational source the SqlDataSource reads from.
-- In a real deployment this table is owned by another system; created here so the
-- service runs end-to-end out of the box.
CREATE TABLE IF NOT EXISTS raw_usage (
    id         BIGSERIAL PRIMARY KEY,
    uid        VARCHAR(128)   NOT NULL,
    metric     VARCHAR(128)   NOT NULL,
    amount     NUMERIC(18, 4) NOT NULL,
    event_date DATE           NOT NULL
);
