-- One notice per recipient (ouracademy/srtomy-api#249, ADR 0014). The text is built when it is
-- read, so only ids are kept. organization_id and about_person_id have no foreign key on purpose:
-- a notice lasts 90 days and must never stop a node or a person from being deleted.
CREATE TABLE notification (
    id uuid PRIMARY KEY,
    type varchar(40) NOT NULL,
    recipient_id uuid NOT NULL REFERENCES app_user(id),
    organization_id uuid NOT NULL,
    about_person_id uuid,
    data jsonb NOT NULL DEFAULT '{}',
    created_at timestamp(6) with time zone NOT NULL,
    read_at timestamp(6) with time zone
);

CREATE INDEX notification_recipient_id_created_at_idx ON notification(recipient_id, created_at DESC);
-- The daily sweep deletes by age, whoever the recipient is.
CREATE INDEX notification_created_at_idx ON notification(created_at);
