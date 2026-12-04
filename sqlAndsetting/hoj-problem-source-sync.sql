-- BROJ 题目来源归一：把「来源」标签的值写入 problem.source
-- 之后题目列表的「来源」行按 problem.source 文本匹配，不再按 problem_tag 关联。
-- 幂等：重复执行不会产生变化（只更新 source 与标签名不一致的行）。
-- 无「来源」标签的题目保持原 source 不变。

START TRANSACTION;

-- 1) 有来源标签的题目：source = 标签名（含把旧文本覆盖成规范值）
UPDATE `problem` p
JOIN `problem_tag` pt ON pt.pid = p.id
JOIN `tag` t ON t.id = pt.tid AND t.tcid = 1
SET p.source = t.name
WHERE p.source IS NULL OR p.source <> t.name;

-- 2) 校验用：各来源标签对应的题目数应等于 source 文本命中数（见 README 验证命令）
COMMIT;
