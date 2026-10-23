-- V31: WhatsApp one-tap reminders (M7.11, D50, D57). Staff open wa.me with a filled-in message; nothing is
-- sent through Meta's API. The gym edits its own templates per list and language (built-in defaults until
-- edited), and every tap is recorded once per occasion so two staff do not message the same member twice.

CREATE TABLE whatsapp_templates (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    kind VARCHAR(20) NOT NULL,
    language VARCHAR(10) NOT NULL,
    body VARCHAR(600) NOT NULL,
    updated_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_whatsapp_templates_kind CHECK (kind IN ('RENEWAL_DUE', 'EXPIRED', 'BIRTHDAY', 'INACTIVE', 'FOLLOW_UP')),
    CONSTRAINT chk_whatsapp_templates_language CHECK (language IN ('ENGLISH', 'HINDI')),
    CONSTRAINT uq_whatsapp_templates_gym_kind_language UNIQUE (gym_id, kind, language)
);

-- One row per message occasion: ref_key names the occasion (a membership end date, a birthday year, a
-- follow-up date...), so the same member shows as "sent" until the next occasion comes.
CREATE TABLE whatsapp_sends (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id) ON DELETE SET NULL,
    kind VARCHAR(20) NOT NULL,
    target_id BIGINT NOT NULL,
    ref_key VARCHAR(40) NOT NULL,
    sent_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_whatsapp_sends_kind CHECK (kind IN ('RENEWAL_DUE', 'EXPIRED', 'BIRTHDAY', 'INACTIVE', 'FOLLOW_UP')),
    CONSTRAINT uq_whatsapp_sends_occasion UNIQUE (gym_id, kind, target_id, ref_key)
);

CREATE INDEX idx_whatsapp_sends_gym_sent ON whatsapp_sends (gym_id, sent_at DESC);
