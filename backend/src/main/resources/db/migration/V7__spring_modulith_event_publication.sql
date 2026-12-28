-- V7: Spring Modulith 2.0 Event Publication Outbox table (managed explicitly by Flyway)

CREATE TABLE IF NOT EXISTS event_publication (
    id                      UUID NOT NULL PRIMARY KEY,
    publication_date        TIMESTAMPTZ NOT NULL,
    listener_id             VARCHAR(512) NOT NULL,
    serialized_event        TEXT NOT NULL,
    event_type              VARCHAR(512) NOT NULL,
    completion_date         TIMESTAMPTZ,
    last_resubmission_date  TIMESTAMPTZ,
    completion_attempts     INT NOT NULL DEFAULT 0,
    status                  VARCHAR(32)
);

CREATE INDEX IF NOT EXISTS idx_event_pub_incomplete
    ON event_publication (publication_date)
    WHERE completion_date IS NULL;

CREATE TABLE IF NOT EXISTS event_publication_archive (
    id                      UUID NOT NULL PRIMARY KEY,
    publication_date        TIMESTAMPTZ NOT NULL,
    listener_id             VARCHAR(512) NOT NULL,
    serialized_event        TEXT NOT NULL,
    event_type              VARCHAR(512) NOT NULL,
    completion_date         TIMESTAMPTZ,
    last_resubmission_date  TIMESTAMPTZ,
    completion_attempts     INT NOT NULL DEFAULT 0,
    status                  VARCHAR(32)
);
