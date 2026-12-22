-- The plan templates (ouracademy/srtomy-api#211): the one place where what each plan includes and
-- costs is written, read by the limits, the plan of a church and the public catalog of the landing.
-- A price or a limit changes with a new migration that updates its row (`... where code = 'BASIC'`);
-- no copy of these values lives in the code or in srtomy-ui. What each church has is
-- billing_subscription (the trial today; a paid plan with ouracademy/srtomy-api#214), which names
-- one of these templates by its code.
CREATE TABLE billing_plan_template (
    id uuid PRIMARY KEY,
    -- FREE, BASIC or COMPLETE: the name the code knows the plan by.
    code varchar(16) NOT NULL UNIQUE,
    -- Order of the plans, from the cheapest; also which plan comes next to allow more.
    position integer NOT NULL UNIQUE,
    -- What the end user reads, in Spanish.
    name varchar(64) NOT NULL,
    tagline varchar(160) NOT NULL,
    -- ISO 4217, such as PEN; prices include taxes.
    currency varchar(3) NOT NULL,
    monthly_price numeric(10, 2) NOT NULL,
    -- Null when the plan cannot be paid by the year (the free one).
    yearly_price numeric(10, 2),
    -- Null means no maximum.
    max_people integer,
    max_locations integer,
    -- The assistant's monthly quota and the estimated dollar cost the church may reach in a month.
    ai_messages integer NOT NULL,
    ai_max_cost_usd numeric(10, 2) NOT NULL,
    -- WhatsApp reminders a month; null when the plan has none.
    whatsapp_reminders integer,
    -- What the church's own WhatsApp number costs a month on top; null when the plan cannot add it.
    own_number_monthly_price numeric(10, 2),
    -- The plan the landing recommends.
    highlighted boolean NOT NULL DEFAULT false,
    -- What else the plan includes, one line each, in Spanish, after its limits.
    features text[] NOT NULL DEFAULT '{}',
    create_date timestamp(6) without time zone,
    last_modified_date timestamp(6) without time zone
);

INSERT INTO billing_plan_template (
    id, code, position, name, tagline, currency, monthly_price, yearly_price, max_people,
    max_locations, ai_messages, ai_max_cost_usd, whatsapp_reminders, own_number_monthly_price,
    highlighted, features, create_date, last_modified_date
) VALUES
    (
        '019b4a00-0000-7000-8000-000000000001', 'FREE', 1, 'Gratis',
        'Para iglesias que recién empiezan.', 'PEN', 0, NULL, 50, 1, 20, 1.00, NULL, NULL, false,
        ARRAY[
            'Eventos y cursos con asistencia desde el celular',
            'Enlace público para compartir tus eventos'
        ],
        now(), now()
    ),
    (
        '019b4a00-0000-7000-8000-000000000002', 'BASIC', 2, 'Básico',
        'Para iglesias con un equipo que ya se organiza.', 'PEN', 45, 450, 150, 1, 150, 4.86, 50,
        49, false,
        ARRAY['Niveles de acceso propios y exportar a Excel'],
        now(), now()
    ),
    (
        '019b4a00-0000-7000-8000-000000000003', 'COMPLETE', 3, 'Completo',
        'Para iglesias con varias sedes y mucha gente.', 'PEN', 99, 990, NULL, NULL, 800, 10.69,
        400, 49, true,
        ARRAY['Correos a grupos, ofrendas, turnos y voluntarios'],
        now(), now()
    );

-- Every church is linked to the template of its plan, so the plans can be counted (how many
-- churches on each) and a price changes in one place. The 15-day trial gives the limits of
-- COMPLETE on top of the linked plan; it does not change the link. Churches created before
-- billing_subscription had no row: they get one now, on the free plan and with no trial.
ALTER TABLE billing_subscription ADD COLUMN plan_template_id uuid REFERENCES billing_plan_template(id);

UPDATE billing_subscription
SET plan_template_id = (SELECT id FROM billing_plan_template WHERE code = 'FREE')
WHERE plan_template_id IS NULL;

INSERT INTO billing_subscription (
    organization_id, trial_started_on, plan_template_id, create_date, last_modified_date
)
SELECT organization.id, NULL, free.id, now(), now()
FROM organization
CROSS JOIN billing_plan_template AS free
WHERE organization.type = 'CHURCH'
    AND free.code = 'FREE'
    AND NOT EXISTS (
        SELECT 1 FROM billing_subscription WHERE billing_subscription.organization_id = organization.id
    );

ALTER TABLE billing_subscription ALTER COLUMN plan_template_id SET NOT NULL;

CREATE INDEX billing_subscription_plan_template_id_idx ON billing_subscription (plan_template_id);
