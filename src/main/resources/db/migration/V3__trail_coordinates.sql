ALTER TABLE trails ADD COLUMN latitude DOUBLE PRECISION;
ALTER TABLE trails ADD COLUMN longitude DOUBLE PRECISION;
ALTER TABLE trails ADD CONSTRAINT trail_coordinates_valid CHECK (
    (latitude IS NULL AND longitude IS NULL)
    OR (latitude IS NOT NULL AND longitude IS NOT NULL AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
);
