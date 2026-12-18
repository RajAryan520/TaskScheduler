CREATE TABLE jobs (
    id              UUID PRIMARY KEY,
    name            VARCHAR(150) NOT NULL,
    task_type       VARCHAR(64)  NOT NULL,
    payload         TEXT,
    job_type        VARCHAR(32)  NOT NULL,
    cron_expression VARCHAR(100),
    status          VARCHAR(32)  NOT NULL,
    next_run_at     TIMESTAMPTZ  NOT NULL,
    retry_count     INT          NOT NULL DEFAULT 0,
    max_retries     INT          NOT NULL DEFAULT 3,
    locked_by       VARCHAR(100),
    locked_at       TIMESTAMPTZ,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_jobs_poll ON jobs (status, next_run_at);

CREATE TABLE job_executions (
    id             UUID PRIMARY KEY,
    job_id         UUID         NOT NULL,
    attempt_number INT          NOT NULL,
    worker_id      VARCHAR(100) NOT NULL,
    status         VARCHAR(32)  NOT NULL,
    started_at     TIMESTAMPTZ  NOT NULL,
    finished_at    TIMESTAMPTZ,
    duration_ms    BIGINT,
    output         TEXT,
    error_message  TEXT,
    CONSTRAINT fk_job_executions_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
);

CREATE INDEX idx_job_executions_job_id ON job_executions (job_id, started_at DESC);
