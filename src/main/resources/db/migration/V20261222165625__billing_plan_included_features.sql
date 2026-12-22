-- Which paid features each plan includes (ouracademy/srtomy-api#216, ADR 0013): the keys billing
-- checks before letting a church use one. The `features` column stays as the sentences the landing
-- shows. OWN_NUMBER is in no plan: it is bought apart.
ALTER TABLE billing_plan_template ADD COLUMN included_features varchar(32)[] NOT NULL DEFAULT '{}';

UPDATE billing_plan_template
SET included_features = ARRAY['EXCEL_EXPORT']
WHERE code = 'BASIC';

UPDATE billing_plan_template
SET included_features = ARRAY['EXCEL_EXPORT', 'CHURCH_FEATURES']
WHERE code = 'COMPLETE';

-- Own access levels are not a paid feature: every plan has them, the free one too (owner's
-- decision, 2026-12-22). The landing lists them with the free plan and no longer as part of BASIC.
UPDATE billing_plan_template
SET features = ARRAY[
    'Eventos y cursos con asistencia desde el celular',
    'Enlace público para compartir tus eventos',
    'Niveles de acceso propios'
]
WHERE code = 'FREE';

UPDATE billing_plan_template
SET features = ARRAY['Exportar a Excel']
WHERE code = 'BASIC';
