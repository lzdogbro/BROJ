package dto

import "time"

// CommonResult 与 Java 版 top.hcode.hoj.common.result.CommonResult 对齐。
type CommonResult[T any] struct {
	Status int    `json:"status"`
	Data   T      `json:"data"`
	Msg    string `json:"msg"`
}

func Success[T any](data T, msg string) CommonResult[T] {
	return CommonResult[T]{Status: 200, Data: data, Msg: msg}
}

func Error[T any](status int, msg string) CommonResult[T] {
	var zero T
	return CommonResult[T]{Status: status, Data: zero, Msg: msg}
}

// Judge 对齐 JudgeServer 模块的 Judge 实体（JSON 字段为驼峰）。
type Judge struct {
	SubmitID       *int64     `json:"submitId"`
	Pid            *int64     `json:"pid"`
	DisplayPid     string     `json:"displayPid"`
	UID            string     `json:"uid"`
	Username       string     `json:"username"`
	SubmitTime     *time.Time `json:"submitTime"`
	Status         *int       `json:"status"`
	Share          bool       `json:"share"`
	ErrorMessage   *string    `json:"errorMessage"`
	Time           *int       `json:"time"`
	Memory         *int       `json:"memory"`
	Score          *int       `json:"score"`
	Length         *int       `json:"length"`
	Code           string     `json:"code"`
	Language       string     `json:"language"`
	Cid            *int64     `json:"cid"`
	Cpid           *int64     `json:"cpid"`
	Aid            *int64     `json:"aid"`
	Gid            *int64     `json:"gid"`
	Judger         string     `json:"judger"`
	Ip             string     `json:"ip"`
	Version        *int       `json:"version"`
	OiRankScore    *int       `json:"oiRankScore"`
	VjudgeSubmitID *int64     `json:"vjudgeSubmitId"`
}

// ToJudgeDTO 对齐 /judge 的请求体。
type ToJudgeDTO struct {
	Judge                      *Judge `json:"judge"`
	Token                      string `json:"token"`
	RemoteJudgeProblem         string `json:"remoteJudgeProblem"`
	IsHasSubmitIDRemoteReJudge *bool  `json:"isHasSubmitIdRemoteReJudge"`
	Username                   string `json:"username"`
	Password                   string `json:"password"`
	JudgeServerIp              string `json:"judgeServerIp"`
	JudgeServerPort            *int   `json:"judgeServerPort"`
	Index                      *int   `json:"index"`
	Size                       *int   `json:"size"`
}

// TestJudgeReq 对齐在线自测请求。
type TestJudgeReq struct {
	Token            string            `json:"token"`
	MemoryLimit      *int              `json:"memoryLimit"`
	TimeLimit        *int              `json:"timeLimit"`
	StackLimit       *int              `json:"stackLimit"`
	Code             string            `json:"code"`
	Language         string            `json:"language"`
	ExpectedOutput   *string           `json:"expectedOutput"`
	TestCaseInput    string            `json:"testCaseInput"`
	ProblemJudgeMode string            `json:"problemJudgeMode"`
	IsRemoveEndBlank bool              `json:"isRemoveEndBlank"`
	IsFileIO         bool              `json:"isFileIO"`
	IoReadFileName   string            `json:"ioReadFileName"`
	IoWriteFileName  string            `json:"ioWriteFileName"`
	UniqueKey        string            `json:"uniqueKey"`
	ExtraFile        map[string]string `json:"extraFile"`
}

// CompileDTO 对齐 SPJ / 交互题编译请求。
type CompileDTO struct {
	Token      string            `json:"token"`
	Code       string            `json:"code"`
	Pid        *int64            `json:"pid"`
	Language   string            `json:"language"`
	ExtraFiles map[string]string `json:"extraFiles"`
}

// TestJudgeRes 对齐在线自测的响应体（Java 侧只有 status/time/memory/stdout/stderr 有值，
// input/expectedOutput/problemJudgeMode 由 backend 收到后回填）。
type TestJudgeRes struct {
	Status           int     `json:"status"`
	Time             int64   `json:"time"`
	Memory           int64   `json:"memory"`
	Input            *string `json:"input"`
	ExpectedOutput   *string `json:"expectedOutput"`
	Stdout           string  `json:"stdout"`
	Stderr           string  `json:"stderr"`
	ProblemJudgeMode *string `json:"problemJudgeMode"`
}

// Problem 判题所需的题目字段（从 MySQL 读取）。
type Problem struct {
	ID               int64  `db:"id"`
	ProblemID        string `db:"problem_id"`
	JudgeMode        string `db:"judge_mode"`
	JudgeCaseMode    string `db:"judge_case_mode"`
	Type             int    `db:"type"`
	IoScore          int    `db:"io_score"`
	Difficulty       int    `db:"difficulty"`
	TimeLimit        int    `db:"time_limit"`
	MemoryLimit      int    `db:"memory_limit"`
	StackLimit       int    `db:"stack_limit"`
	IsRemoveEndBlank bool   `db:"is_remove_end_blank"`
	IsFileIO         bool   `db:"is_file_io"`
	IoReadFileName   string `db:"io_read_file_name"`
	IoWriteFileName  string `db:"io_write_file_name"`
	UserExtraFile    string `db:"user_extra_file"`
	JudgeExtraFile   string `db:"judge_extra_file"`
	SpjLanguage      string `db:"spj_language"`
	SpjCode          string `db:"spj_code"`
	CaseVersion      string `db:"case_version"`
}

// Language 编译/运行命令配置。
type Language struct {
	Name           string `db:"name"`
	CompileCommand string `db:"compile_command"`
	IsSpj          bool   `db:"is_spj"`
}
