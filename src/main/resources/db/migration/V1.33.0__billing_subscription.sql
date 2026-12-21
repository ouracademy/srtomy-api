-- What a church has with its plan (ouracademy/srtomy-api#213). One row per church; a church with no
-- row (created before this migration) is on the free plan. Only the start of the 15-day trial is
-- stored: TRIAL or FREE is computed from it and the clock, never stored.
CREATE TABLE billing_subscription (
    organization_id uuid PRIMARY KEY REFERENCES organization(id),
    -- Day (in Lima) the church was created; day 1 of the trial.
    trial_started_on date,
    create_date timestamp(6) without time zone,
    last_modified_date timestamp(6) without time zone
);
