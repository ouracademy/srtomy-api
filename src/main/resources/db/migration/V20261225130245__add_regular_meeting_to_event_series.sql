-- Marks the series that are a regular meeting of their node; the node's schedule is built from them
-- (ADR 0017). Additive: the free-text organization.schedule stays.
ALTER TABLE event_series ADD COLUMN regular_meeting boolean NOT NULL DEFAULT false;
