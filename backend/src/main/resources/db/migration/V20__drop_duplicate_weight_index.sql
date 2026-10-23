-- V20: M6.4 index review. idx_weight_logs_member_date (V6) has the same columns as the index behind
-- uq_weight_logs_member_date, so every weight log was written to two identical indexes (7 MB at
-- 10 gyms x 3000 members x 90 days). The unique constraint's index serves the same queries.
DROP INDEX IF EXISTS idx_weight_logs_member_date;
