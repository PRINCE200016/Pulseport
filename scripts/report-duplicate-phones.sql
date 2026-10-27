-- Round 1 #7 (D68): members of the same gym who share a phone number, after normalisation.
-- Read-only report. Existing duplicates are never merged or changed automatically; the gym decides.
-- Normalisation matches PhoneNumbers.normalize: digits only, then a leading 91 (12 digits) or 0
-- (11 digits) is dropped, leaving the 10-digit mobile number.
--
-- Usage: psql "$DATABASE_URL" -f scripts/report-duplicate-phones.sql

WITH normalised AS (
    SELECT u.id, u.gym_id, u.user_code AS member_code, u.full_name, u.status,
           CASE
               WHEN length(d.digits) = 12 AND d.digits LIKE '91%' THEN substr(d.digits, 3)
               WHEN length(d.digits) = 11 AND d.digits LIKE '0%' THEN substr(d.digits, 2)
               ELSE d.digits
           END AS phone
    FROM users u
    CROSS JOIN LATERAL (SELECT regexp_replace(coalesce(u.phone, ''), '[^0-9]', '', 'g') AS digits) d
    WHERE u.role = 'MEMBER' AND u.gym_id IS NOT NULL
),
groups AS (
    SELECT gym_id, phone, count(*) AS members
    FROM normalised
    WHERE phone <> ''
    GROUP BY gym_id, phone
    HAVING count(*) > 1
)
-- 1. Duplicate groups per gym
SELECT g.gym_code, g.name AS gym, count(*) AS duplicate_groups, sum(gr.members) AS members_involved
FROM groups gr JOIN gyms g ON g.id = gr.gym_id
GROUP BY g.gym_code, g.name
ORDER BY duplicate_groups DESC, g.gym_code;

-- 2. The members in each group
WITH normalised AS (
    SELECT u.id, u.gym_id, u.user_code AS member_code, u.full_name, u.status,
           CASE
               WHEN length(d.digits) = 12 AND d.digits LIKE '91%' THEN substr(d.digits, 3)
               WHEN length(d.digits) = 11 AND d.digits LIKE '0%' THEN substr(d.digits, 2)
               ELSE d.digits
           END AS phone
    FROM users u
    CROSS JOIN LATERAL (SELECT regexp_replace(coalesce(u.phone, ''), '[^0-9]', '', 'g') AS digits) d
    WHERE u.role = 'MEMBER' AND u.gym_id IS NOT NULL
)
SELECT g.gym_code, n.phone, n.member_code, n.full_name, n.status
FROM normalised n JOIN gyms g ON g.id = n.gym_id
WHERE n.phone <> '' AND (n.gym_id, n.phone) IN (
    SELECT gym_id, phone FROM normalised WHERE phone <> '' GROUP BY gym_id, phone HAVING count(*) > 1)
ORDER BY g.gym_code, n.phone, n.member_code;
