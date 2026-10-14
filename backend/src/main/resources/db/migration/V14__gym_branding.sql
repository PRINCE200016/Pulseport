-- V14: gym branding (spec 11.7, M6.3). The logo itself lives in external image storage (Cloudinary,
-- decided by the user on 2026-10-13); only its HTTPS delivery URL is stored here (D19: no images in the DB).
ALTER TABLE gyms ADD COLUMN logo_url VARCHAR(500) CHECK (logo_url LIKE 'https://%');
