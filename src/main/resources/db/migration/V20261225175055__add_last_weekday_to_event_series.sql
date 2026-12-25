-- A monthly series that goes on the last weekday of the month keeps doing so when a series that
-- starts on a fourth week takes over from it: its first date alone would say "fourth".
ALTER TABLE event_series ADD COLUMN last_weekday boolean NOT NULL DEFAULT false;
