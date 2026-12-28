-- Optional PostGIS spatial upgrade for PostgreSQL deployments with PostGIS installed.
-- Native PostgreSQL 16/18 without PostGIS uses indexed lat/lng columns and Haversine SQL.

CREATE EXTENSION IF NOT EXISTS postgis;

ALTER TABLE vendors
    ADD COLUMN IF NOT EXISTS geo_location geography(Point, 4326);

UPDATE vendors
SET geo_location = ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography
WHERE latitude IS NOT NULL AND longitude IS NOT NULL AND geo_location IS NULL;

CREATE INDEX IF NOT EXISTS idx_vendors_geo_gist ON vendors USING gist (geo_location);
