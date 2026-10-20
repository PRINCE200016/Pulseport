-- V23: enquiries and trial passes (M7.2). People who visit or call a branch before joining, with a
-- follow-up date, a status pipeline, notes and an optional free trial pass. Feature ENQUIRIES (D48).

CREATE TABLE enquiries (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    name VARCHAR(100) NOT NULL,
    phone VARCHAR(10) NOT NULL,
    email VARCHAR(255),
    source VARCHAR(20) NOT NULL
        CHECK (source IN ('WALK_IN', 'PHONE', 'INSTAGRAM', 'WHATSAPP', 'REFERRAL', 'WEBSITE', 'OTHER')),
    interest VARCHAR(200),
    status VARCHAR(20) NOT NULL DEFAULT 'NEW'
        CHECK (status IN ('NEW', 'FOLLOW_UP', 'TRIAL', 'JOINED', 'LOST')),
    next_follow_up DATE,
    lost_reason VARCHAR(200),
    trial_code VARCHAR(12),
    trial_start DATE,
    trial_end DATE,
    member_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_enquiries_trial_code UNIQUE (trial_code),
    CONSTRAINT ck_enquiries_lost_reason CHECK (status <> 'LOST' OR lost_reason IS NOT NULL),
    CONSTRAINT ck_enquiries_trial CHECK (trial_code IS NULL OR (trial_start IS NOT NULL AND trial_end >= trial_start))
);

CREATE INDEX idx_enquiries_branch_status ON enquiries (gym_id, branch_id, status);
CREATE INDEX idx_enquiries_follow_up ON enquiries (gym_id, next_follow_up) WHERE status IN ('NEW', 'FOLLOW_UP', 'TRIAL');

CREATE TABLE enquiry_notes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    enquiry_id BIGINT NOT NULL REFERENCES enquiries(id) ON DELETE CASCADE,
    note VARCHAR(500) NOT NULL,
    created_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_enquiry_notes_enquiry ON enquiry_notes (enquiry_id, created_at);
