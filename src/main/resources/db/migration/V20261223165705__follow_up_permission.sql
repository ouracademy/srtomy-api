-- ADR 0014: "members.follow_up" says who is told when someone stops coming. The Owner,
-- Administrator and Leader levels carry it; a church adds it to its own levels if it wants to.
UPDATE iam_role
SET permissions = array_append(permissions, 'members.follow_up')
WHERE id IN ('0195f0a0-0000-7000-8000-000000000001',
             '0195f0a0-0000-7000-8000-000000000002',
             '0195f0a0-0000-7000-8000-000000000003')
  AND NOT ('members.follow_up' = ANY (permissions));
