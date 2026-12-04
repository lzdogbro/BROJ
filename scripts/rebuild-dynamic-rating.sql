START TRANSACTION;
DELETE FROM problem_dynamic_rating;
INSERT INTO problem_dynamic_rating (pid,sample_submissions,accepted_submissions,solve_rate,rating,formula_version,calculated_at)
SELECT p.id, x.submissions, x.accepted, x.accepted / x.submissions,
 CASE WHEN x.submissions >= 20 THEN LEAST(2000, GREATEST(800, ROUND(800 + 1200 * (1 - x.accepted / x.submissions)))) ELSE NULL END,
 'v1', NOW()
FROM problem p JOIN (SELECT pid, COUNT(*) submissions, SUM(status = 0) accepted FROM judge WHERE cid = 0 AND gid IS NULL GROUP BY pid) x ON x.pid = p.id;
DELETE FROM user_dynamic_rating;
INSERT INTO user_dynamic_rating (uid,solved_count,rating,calculated_at)
SELECT a.uid, COUNT(*), COALESCE(SUM(r.rating), 0), NOW()
FROM (SELECT DISTINCT uid,pid FROM judge WHERE cid=0 AND gid IS NULL AND status=0) a
JOIN problem_dynamic_rating r ON r.pid=a.pid AND r.rating IS NOT NULL GROUP BY a.uid;
COMMIT;
