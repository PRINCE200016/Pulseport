-- V37: member app v3 (D88). The mood of the day on the daily log: 1 (low) to 5 (great); NULL when not logged.
ALTER TABLE daily_health_logs ADD COLUMN mood SMALLINT;
ALTER TABLE daily_health_logs ADD CONSTRAINT chk_daily_health_logs_mood CHECK (mood BETWEEN 1 AND 5);
