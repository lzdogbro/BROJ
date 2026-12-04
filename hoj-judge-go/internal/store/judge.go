package store

import (
	"context"
	"database/sql"
	"fmt"
	"strings"

	"github.com/broj/judge-go/internal/dto"
)

// LoadProblem 读取判题所需题目字段。
func LoadProblem(ctx context.Context, db *sql.DB, pid int64) (*dto.Problem, error) {
	row := db.QueryRowContext(ctx, `SELECT id, IFNULL(problem_id,''), IFNULL(judge_mode,'default'),
		IFNULL(judge_case_mode,'default'), type, io_score, difficulty,
		time_limit, memory_limit, stack_limit, is_remove_end_blank,
		is_file_io, IFNULL(io_read_file_name,''), IFNULL(io_write_file_name,''),
		IFNULL(user_extra_file,''), IFNULL(judge_extra_file,''),
		IFNULL(spj_language,''), IFNULL(spj_code,''), IFNULL(case_version,'')
		FROM problem WHERE id = ?`, pid)
	var p dto.Problem
	if err := row.Scan(&p.ID, &p.ProblemID, &p.JudgeMode, &p.JudgeCaseMode, &p.Type,
		&p.IoScore, &p.Difficulty, &p.TimeLimit, &p.MemoryLimit, &p.StackLimit, &p.IsRemoveEndBlank,
		&p.IsFileIO, &p.IoReadFileName, &p.IoWriteFileName,
		&p.UserExtraFile, &p.JudgeExtraFile,
		&p.SpjLanguage, &p.SpjCode, &p.CaseVersion); err != nil {
		if err == sql.ErrNoRows {
			return nil, fmt.Errorf("题号 %d 不存在", pid)
		}
		return nil, err
	}
	return &p, nil
}

// JudgeCaseRow 单个测试点结果。
type JudgeCaseRow struct {
	SubmitID   int64
	UID        string
	Pid        int64
	CaseID     sql.NullInt64
	Status     int
	TimeMs     int
	MemoryKB   int
	Score      sql.NullInt64
	GroupNum   sql.NullInt64
	Seq        int
	Mode       string
	InputData  string
	OutputData string
	UserOutput sql.NullString
}

// UpdateJudge 写回整体判题结果。errMsg/score/oiRank 为 nil 时不更新对应列（对齐 Java 的 NULL 语义）。
func UpdateJudge(ctx context.Context, db *sql.DB, submitID int64, status int, errMsg *string,
	timeMs, memoryKB int, judger string, score, oiRank *int) error {
	sets := []string{"status=?", "time=?", "memory=?", "judger=?"}
	args := []any{status, timeMs, memoryKB, judger}
	if errMsg != nil {
		msg := *errMsg
		if len(msg) > 1024*1024 {
			msg = msg[:1024*1024]
		}
		sets = append(sets, "error_message=?")
		args = append(args, msg)
	}
	if score != nil {
		sets = append(sets, "score=?")
		args = append(args, *score)
	}
	if oiRank != nil {
		sets = append(sets, "oi_rank_score=?")
		args = append(args, *oiRank)
	}
	args = append(args, submitID)
	_, err := db.ExecContext(ctx, "UPDATE judge SET "+strings.Join(sets, ", ")+" WHERE submit_id=?", args...)
	return err
}

// InsertJudgeCases 批量写入测试点结果。
func InsertJudgeCases(ctx context.Context, db *sql.DB, rows []JudgeCaseRow) error {
	if len(rows) == 0 {
		return nil
	}
	tx, err := db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	stmt, err := tx.PrepareContext(ctx, `INSERT INTO judge_case
		(submit_id, uid, pid, case_id, status, time, memory, score, group_num, seq, mode,
		 input_data, output_data, user_output)
		VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)`)
	if err != nil {
		_ = tx.Rollback()
		return err
	}
	defer stmt.Close()
	for _, r := range rows {
		if _, err := stmt.ExecContext(ctx, r.SubmitID, r.UID, r.Pid, r.CaseID, r.Status,
			r.TimeMs, r.MemoryKB, r.Score, r.GroupNum, r.Seq, r.Mode,
			r.InputData, r.OutputData, r.UserOutput); err != nil {
			_ = tx.Rollback()
			return err
		}
	}
	return tx.Commit()
}
