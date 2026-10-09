-- Flyway Migration: V1__baseline.sql
-- Baseline schema: job_runs and audit_logs (Spec 7.7)

CREATE TABLE IF NOT EXISTS job_runs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_name VARCHAR(30) NOT NULL,
    run_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    summary TEXT,
    CONSTRAINT uq_job_runs_name_date UNIQUE (job_name, run_date)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_user_id BIGINT,
    gym_id BIGINT,
    action VARCHAR(40) NOT NULL,
    target_type VARCHAR(40),
    target_id BIGINT,
    details JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_gym_created ON audit_logs (gym_id, created_at);
