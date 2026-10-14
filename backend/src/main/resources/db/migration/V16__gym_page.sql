-- V16: gym welcome page (add-on W1, D41). What a gym publishes on the page its branch QR opens:
-- story, facilities, opening hours, contact links, an optional offer and up to 6 photos. Only what
-- the owner enters here is public; photos live in external image storage (D19), only their URLs here.

CREATE TABLE gym_pages (
    gym_id BIGINT PRIMARY KEY REFERENCES gyms(id) ON DELETE CASCADE,
    tagline VARCHAR(120),
    about VARCHAR(2000),
    welcome_message VARCHAR(500),
    -- Codes from a fixed list (GymPageFacility), e.g. ["CARDIO","WEIGHTS","STEAM"]
    facilities JSONB NOT NULL DEFAULT '[]'::jsonb,
    -- Seven entries Monday first: [{"day":"MON","closed":false,"opens":"06:00","closes":"22:00"}, ...]
    opening_hours JSONB NOT NULL DEFAULT '[]'::jsonb,
    whatsapp VARCHAR(10),
    instagram VARCHAR(30),
    website VARCHAR(200) CHECK (website IS NULL OR website LIKE 'https://%'),
    offer_title VARCHAR(80),
    offer_details VARCHAR(300),
    offer_ends_on DATE,
    show_prices BOOLEAN NOT NULL DEFAULT true,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- One row per photo slot (1-6); the slot is also the image's fixed public id in storage, so a gym can
-- never hold more than six images there either.
CREATE TABLE gym_photos (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    slot SMALLINT NOT NULL CHECK (slot BETWEEN 1 AND 6),
    url VARCHAR(500) NOT NULL CHECK (url LIKE 'https://%'),
    caption VARCHAR(80),
    position SMALLINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_gym_photos_slot UNIQUE (gym_id, slot)
);

CREATE INDEX idx_gym_photos_gym ON gym_photos (gym_id, position);
