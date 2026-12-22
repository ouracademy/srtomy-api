-- Which paid features each plan includes (ouracademy/srtomy-api#216, ADR 0013): the keys billing
-- checks before letting a church use one. The `features` column stays as the sentences the landing
-- shows. OWN_NUMBER is in no plan: it is bought apart.
ALTER TABLE billing_plan_template ADD COLUMN included_features varchar(32)[] NOT NULL DEFAULT '{}';

UPDATE billing_plan_template
SET included_features = ARRAY['CUSTOM_ROLES', 'EXCEL_EXPORT']
WHERE code = 'BASIC';

UPDATE billing_plan_template
SET included_features = ARRAY['CUSTOM_ROLES', 'EXCEL_EXPORT', 'CHURCH_FEATURES']
WHERE code = 'COMPLETE';
