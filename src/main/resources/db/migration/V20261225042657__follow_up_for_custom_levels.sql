-- V20261223165705 gave "members.follow_up" to the predefined levels Owner, Administrator and Leader,
-- not to the churches' own. Nobody hands out a permission they lack, so a church's own level that
-- could assign Leader no longer could. Whoever had every other permission of Leader gets it too,
-- counting what the Member level already gives to everyone who holds a position.
UPDATE iam_role r
SET permissions = array_append(r.permissions, added.permission)
FROM iam_role leader, iam_role member,
     (VALUES ('members.follow_up'::varchar)) AS added (permission)
WHERE leader.id = '0195f0a0-0000-7000-8000-000000000003'
  AND member.id = '0195f0a0-0000-7000-8000-000000000005'
  AND r.church_id IS NOT NULL
  AND (r.permissions || member.permissions) @> array_remove(leader.permissions, added.permission)
  AND NOT (added.permission = ANY (r.permissions));

-- The same for the permissions a position carries on its own (outside any level).
INSERT INTO position_permission (position_id, permission)
SELECT pp.position_id, added.permission
FROM position_permission pp
JOIN iam_role leader ON leader.id = '0195f0a0-0000-7000-8000-000000000003'
JOIN iam_role member ON member.id = '0195f0a0-0000-7000-8000-000000000005'
CROSS JOIN (VALUES ('members.follow_up'::varchar)) AS added (permission)
GROUP BY pp.position_id, leader.permissions, member.permissions, added.permission
HAVING array_agg(pp.permission::varchar) || member.permissions::varchar[]
       @> array_remove(leader.permissions, added.permission)::varchar[]
ON CONFLICT DO NOTHING;
