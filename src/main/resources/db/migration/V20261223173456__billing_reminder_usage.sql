-- WhatsApp template reminders queued per church and month (ouracademy/srtomy-api#219). The count
-- only changes with one atomic statement, so two runs of the job never go past the plan.
CREATE TABLE billing_reminder_usage (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organization(id),
    -- First day of the month (in Lima) the count belongs to.
    month date NOT NULL,
    reminders integer NOT NULL DEFAULT 0,
    create_date timestamp(6) without time zone,
    last_modified_date timestamp(6) without time zone,
    UNIQUE (organization_id, month)
);
