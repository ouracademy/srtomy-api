-- V20261223165705 gave "members.follow_up" to the predefined Leader level only. Nobody hands out a
-- permission they lack, so a church's own level that could assign Leader no longer could. Whoever
-- had every other permission of Leader gets it too.
UPDATE iam_role r
SET permissions = array_append(r.permissions, 'members.follow_up')
FROM iam_role leader
WHERE leader.id = '0195f0a0-0000-7000-8000-000000000003'
  AND r.church_id IS NOT NULL
  AND r.permissions @> array_remove(leader.permissions, 'members.follow_up')
  AND NOT ('members.follow_up' = ANY (r.permissions));

-- The same for the permissions a position carries on its own (outside any level).
INSERT INTO position_permission (position_id, permission)
SELECT pp.position_id, 'members.follow_up'
FROM position_permission pp
JOIN iam_role leader ON leader.id = '0195f0a0-0000-7000-8000-000000000003'
GROUP BY pp.position_id, leader.permissions
HAVING array_agg(pp.permission::text) @> array_remove(leader.permissions, 'members.follow_up')
ON CONFLICT DO NOTHING;
