-- V21: branch location for directions (D52). Each branch is its own place, so the location lives on the
-- branch. latitude/longitude come from the owner's phone ("Use my current location") or a pasted Google
-- Maps link; map_url keeps a pasted link (short maps.app.goo.gl links cannot be read for coordinates).
-- The gym welcome page's Directions button navigates to the coordinates, else opens the link, else
-- searches the address.
ALTER TABLE branches
    ADD COLUMN latitude NUMERIC(9, 6),
    ADD COLUMN longitude NUMERIC(9, 6),
    ADD COLUMN map_url VARCHAR(500),
    ADD CONSTRAINT chk_branches_coordinates CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude IS NOT NULL AND longitude IS NOT NULL
            AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180));
