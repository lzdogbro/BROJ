package store

import (
	"context"
	"database/sql"
	"strconv"
)

// RegisterJudgeServer 对齐 Java StartupRunner：启动时按 ip:port 重建本地判题机登记行。
// 没有这行时，backend 的 ChooseUtils 只会拿到 Nacos 实例却匹配不到 judge_server，任务永远选不到机器。
func RegisterJudgeServer(ctx context.Context, db *sql.DB, name, ip string, port, maxTask, cpuCore int) error {
	tx, err := db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	if _, err := tx.ExecContext(ctx, `DELETE FROM judge_server WHERE ip=? AND port=?`, ip, port); err != nil {
		_ = tx.Rollback()
		return err
	}
	_, err = tx.ExecContext(ctx, `INSERT INTO judge_server
		(name, ip, port, url, cpu_core, task_number, max_task_number, status, is_remote, cf_submittable)
		VALUES (?,?,?,?,?,0,?,0,0,1)`,
		name, ip, port, ip+":"+strconv.Itoa(port), cpuCore, maxTask)
	if err != nil {
		_ = tx.Rollback()
		return err
	}
	return tx.Commit()
}

// MarkJudgeStatus 更新判题过程状态；返回 false 表示该提交已被取消/删除。
// -4 = Constants.Judge.STATUS_CANCELLED。
func MarkJudgeStatus(ctx context.Context, db *sql.DB, submitID int64, status int, judger string) (bool, error) {
	res, err := db.ExecContext(ctx,
		`UPDATE judge SET status=?, judger=? WHERE submit_id=? AND status <> -4`,
		status, judger, submitID)
	if err != nil {
		return false, err
	}
	n, err := res.RowsAffected()
	if err != nil {
		return false, err
	}
	return n > 0, nil
}
