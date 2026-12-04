package judge

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"math"
	"path/filepath"
	"strings"

	"github.com/broj/judge-go/internal/config"
	"github.com/broj/judge-go/internal/dto"
	"github.com/broj/judge-go/internal/language"
	"github.com/broj/judge-go/internal/sandbox"
	"github.com/broj/judge-go/internal/store"
	"github.com/broj/judge-go/internal/testcase"
)

const (
	maxProcessNumber = 128
	maxOutputBytes   = 32 << 20
	maxStderrBytes   = 16 << 20
)

// caseResult 单个测试点的判定结果。
type caseResult struct {
	status int
	errMsg string
	pct    *float64
	timeMs int
	memKB  int
}

// Pipeline 判题流水线。sem 复刻 Java 版 max-task-num 的并发语义。
type Pipeline struct {
	cfg *config.Config
	db  *sql.DB
	sb  *sandbox.Client
	sem chan struct{}
}

func NewPipeline(cfg *config.Config, db *sql.DB, sb *sandbox.Client, maxTask int) *Pipeline {
	if maxTask <= 0 {
		maxTask = 1
	}
	return &Pipeline{cfg: cfg, db: db, sb: sb, sem: make(chan struct{}, maxTask)}
}

// Version 返回判题机信息（/version）。
func (p *Pipeline) Version() map[string]any {
	return map[string]any{
		"version":         "3.0.0-go",
		"name":            p.cfg.ServerName,
		"judgeServerName": p.cfg.ServerName,
		"maxTaskNum":      p.cfg.MaxTaskNum,
	}
}

// Judge 主流程：编译 → 逐测试点运行 → 比对 → 汇总 → 写库。
func (p *Pipeline) Judge(ctx context.Context, payload *dto.ToJudgeDTO) error {
	p.sem <- struct{}{}
	defer func() { <-p.sem }()

	j := payload.Judge
	submitID, pid := *j.SubmitID, *j.Pid

	// 对齐 Java JudgeServiceImpl：进入编译阶段，取消/删除的提交直接放弃
	started, err := store.MarkJudgeStatus(ctx, p.db, submitID, StatusCompiling, p.cfg.ServerName)
	if err != nil {
		log.Printf("[Judge] 提交 %d 标记 COMPILING 失败: %v", submitID, err)
	} else if !started {
		log.Printf("[Judge] 提交 %d 已取消或不存在，跳过", submitID)
		return nil
	}

	problem, err := store.LoadProblem(ctx, p.db, pid)
	if err != nil {
		_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr("题目信息读取失败: "+err.Error()), 0, 0, p.cfg.ServerName, nil, nil)
		return nil
	}
	isSPJ := problem.JudgeMode == "spj"
	isInteractive := problem.JudgeMode == "interactive"
	if !isSPJ && !isInteractive && problem.JudgeMode != "" && problem.JudgeMode != "default" {
		return fmt.Errorf("题目 %s 使用未知判题模式 %q，Go 判题机暂不支持", problem.ProblemID, problem.JudgeMode)
	}
	// 交互题忽略文件 IO（Java 的 InteractiveJudge 不传 isFileIO）
	useFileIO := problem.IsFileIO && !isInteractive
	if useFileIO && (strings.TrimSpace(problem.IoReadFileName) == "" || strings.TrimSpace(problem.IoWriteFileName) == "") {
		_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr("文件 IO 题目未配置输入/输出文件名"), 0, 0, p.cfg.ServerName, nil, nil)
		return nil
	}

	spec, err := language.Get(j.Language)
	if err != nil {
		_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr(err.Error()), 0, 0, p.cfg.ServerName, nil, nil)
		return nil
	}

	// 与 Java 版 JudgeContext.Judge 一致：非 C/C++ 语言的时限和内存 ×2
	timeLimit, memLimit := problem.TimeLimit, problem.MemoryLimit
	if !isCStyle(spec.SrcPath) {
		timeLimit *= 2
		memLimit *= 2
	}

	// 1) 编译：解释型语言（JS/PHP/Ruby）没有 compile 段，源码即“可执行文件”
	var fileID string
	var inlineSrc string
	if strings.TrimSpace(spec.Compile.Command) != "" {
		var ceMsg string
		fileID, ceMsg, err = p.compile(ctx, spec, j.Code)
		if err != nil {
			_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr("编译调用异常: "+err.Error()), 0, 0, p.cfg.ServerName, nil, nil)
			return nil
		}
		if fileID == "" {
			_ = store.UpdateJudge(ctx, p.db, submitID, StatusCE, msgPtr(ceMsg), 0, 0, p.cfg.ServerName, nil, nil)
			return nil
		}
		defer p.sb.DeleteFile(context.Background(), fileID)
	} else {
		inlineSrc = j.Code
	}

	// 2) 测试点
	data, err := testcase.Scan(p.cfg.TestcaseDir, pid)
	if err != nil {
		_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr(err.Error()), 0, 0, p.cfg.ServerName, nil, nil)
		return nil
	}
	cases := data.Cases
	// 与 Java 版一致：ACM 题用题目配置的 judgeCaseMode，OI 题用 info 里的
	judgeCaseMode := data.JudgeCaseMode
	if problem.Type == 0 {
		judgeCaseMode = problem.JudgeCaseMode
	}

	// SPJ 题：先确保特判程序已编译且版本匹配
	var spjSpec *language.Spec
	var spjExe string
	if isSPJ {
		spjSpec, spjExe, err = p.ensureSPJ(ctx, problem)
		if err != nil {
			_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr(err.Error()), 0, 0, p.cfg.ServerName, nil, nil)
			return nil
		}
	}

	// 交互题：先确保交互程序已编译且版本匹配
	var interSpec *language.Spec
	var interExe string
	if isInteractive {
		interSpec, interExe, err = p.ensureInteractive(ctx, problem)
		if err != nil {
			_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr(err.Error()), 0, 0, p.cfg.ServerName, nil, nil)
			return nil
		}
	}

	// 对齐 Java JudgeStrategy：编译/准备完成后进入 JUDGING
	_, _ = store.MarkJudgeStatus(ctx, p.db, submitID, StatusJudging, p.cfg.ServerName)

	testTime := int64(timeLimit) + 200

	// judgeOne 运行并判定单个测试点。
	judgeOne := func(c testcase.Case) (store.JudgeCaseRow, caseResult, error) {
		var out caseResult
		var runErr error
		if isInteractive {
			out, runErr = p.runInteractiveCase(ctx, spec, interSpec, problem, c, fileID, inlineSrc,
				testTime, timeLimit, memLimit, interExe)
		} else {
			var res sandbox.Result
			res, runErr = p.runCase(ctx, spec, fileID, inlineSrc, c, testTime, memLimit, problem.StackLimit,
				useFileIO, problem.IoReadFileName, problem.IoWriteFileName)
			if runErr == nil {
				st, msg, pct := p.evaluate(ctx, res, c, problem, timeLimit, memLimit, spjSpec, spjExe)
				out = caseResult{status: st, errMsg: msg, pct: pct,
					timeMs: int(res.Time / 1e6), memKB: int(res.Memory / 1024)}
			}
		}
		if runErr != nil {
			return store.JudgeCaseRow{}, out, runErr
		}

		// ACM 题不写 judge_case.score；OI 题 AC 记该点满分、PC 按百分比折算
		var caseScore sql.NullInt64
		if problem.Type != 0 {
			caseScore = sql.NullInt64{Valid: true}
			switch {
			case out.status == StatusAC:
				caseScore.Int64 = int64(c.Score)
			case out.status == StatusPA && out.pct != nil:
				caseScore.Int64 = int64(math.Floor(*out.pct * float64(c.Score)))
			}
		}
		caseID := sql.NullInt64{}
		if c.HasCaseID {
			caseID = sql.NullInt64{Int64: c.CaseID, Valid: true}
		}
		// Java 只在 errMsg 非空且非 CE 时写 user_output，其余保持 NULL
		var userOut sql.NullString
		if out.status != StatusCE && out.errMsg != "" {
			userOut = sql.NullString{String: out.errMsg, Valid: true}
		}
		return store.JudgeCaseRow{
			SubmitID: submitID, UID: j.UID, Pid: pid,
			CaseID: caseID, Status: out.status, TimeMs: out.timeMs, MemoryKB: out.memKB, Score: caseScore,
			GroupNum: sql.NullInt64{Int64: int64(c.GroupNum), Valid: true}, Seq: c.Num, Mode: judgeCaseMode,
			InputData: filepath.Base(c.InputPath), OutputData: filepath.Base(c.OutputPath),
			UserOutput: userOut,
		}, out, nil
	}

	// skippedRow 构造子任务跳过的测试点（对齐 Java subtaskJudgeAllCase）。
	skippedRow := func(c testcase.Case, seq int) store.JudgeCaseRow {
		var caseScore sql.NullInt64
		if problem.Type != 0 {
			caseScore = sql.NullInt64{Valid: true}
		}
		caseID := sql.NullInt64{}
		if c.HasCaseID {
			caseID = sql.NullInt64{Int64: c.CaseID, Valid: true}
		}
		return store.JudgeCaseRow{
			SubmitID: submitID, UID: j.UID, Pid: pid,
			CaseID: caseID, Status: StatusCancelled, TimeMs: 0, MemoryKB: 0, Score: caseScore,
			GroupNum: sql.NullInt64{Int64: int64(c.GroupNum), Valid: true}, Seq: seq, Mode: judgeCaseMode,
			InputData: filepath.Base(c.InputPath), OutputData: filepath.Base(c.OutputPath),
			UserOutput: sql.NullString{String: "Cancelled: Skipped Judging", Valid: true},
		}
	}

	// Java 的“组内出现 0 分点就跳过该组剩余点”判定
	bad := func(out caseResult) bool {
		return out.status != StatusAC &&
			!(out.status == StatusPA && out.pct != nil && *out.pct > 0)
	}

	rows := make([]store.JudgeCaseRow, 0, len(cases))
	var runErr error
	switch {
	case problem.Type != 0 && judgeCaseMode == "subtask_lowest":
		for _, group := range groupCases(cases) {
			for i, c := range group {
				var row store.JudgeCaseRow
				var out caseResult
				row, out, runErr = judgeOne(c)
				if runErr != nil {
					break
				}
				rows = append(rows, row)
				if bad(out) {
					for _, skipped := range group[i+1:] {
						rows = append(rows, skippedRow(skipped, c.Num))
					}
					break
				}
			}
			if runErr != nil {
				break
			}
		}
	case judgeCaseMode == "ergodic_without_error":
		for _, c := range cases {
			var row store.JudgeCaseRow
			var out caseResult
			row, out, runErr = judgeOne(c)
			if runErr != nil {
				break
			}
			rows = append(rows, row)
			if out.status != StatusAC {
				break
			}
		}
	default:
		for _, c := range cases {
			var row store.JudgeCaseRow
			row, _, runErr = judgeOne(c)
			if runErr != nil {
				break
			}
			rows = append(rows, row)
		}
	}
	if runErr != nil {
		_ = store.UpdateJudge(ctx, p.db, submitID, StatusSE, msgPtr("沙箱调用异常: "+runErr.Error()), 0, 0, p.cfg.ServerName, nil, nil)
		return nil
	}

	if err := store.InsertJudgeCases(ctx, p.db, rows); err != nil {
		log.Printf("[Judge] 提交 %d 写 judge_case 失败: %v", submitID, err)
	}

	var maxTimeMs, maxMemKB int
	for _, row := range rows {
		if row.TimeMs > maxTimeMs {
			maxTimeMs = row.TimeMs
		}
		if row.MemoryKB > maxMemKB {
			maxMemKB = row.MemoryKB
		}
	}

	errorCount := 0
	firstErrIdx := -1
	for i, row := range rows {
		if row.Status != StatusAC {
			errorCount++
			// Java 按 seq 排序后取第一个错误点（同 seq 保持创建顺序）
			if firstErrIdx < 0 || row.Seq < rows[firstErrIdx].Seq {
				firstErrIdx = i
			}
		}
	}
	overall, errMsg := StatusAC, ""
	if errorCount > 0 {
		if problem.Type == 0 || errorCount == len(rows) {
			overall = rows[firstErrIdx].Status
			errMsg = rows[firstErrIdx].UserOutput.String
		} else {
			// OI 题部分测试点通过 → Partial Accepted
			overall = StatusPA
		}
	}

	// OI 计分：default 求和 / subtask_lowest 组内最低 / subtask_average 组内平均
	var judgeScore, oiRank *int
	if problem.Type != 0 {
		score := 0
		switch judgeCaseMode {
		case "subtask_lowest":
			score = sumGroupMin(rows)
		case "subtask_average":
			score = sumGroupAverage(rows)
		default:
			if errorCount == 0 && judgeCaseMode == "default" {
				score = problem.IoScore
			} else {
				for _, row := range rows {
					if row.Score.Valid {
						score += int(row.Score.Int64)
					}
				}
			}
		}
		if problem.IoScore != 0 && score > problem.IoScore {
			score = problem.IoScore
		}
		rank := 0
		if problem.IoScore != 0 {
			rank = int(math.Round(float64(score)*0.1 + 2*float64(problem.Difficulty)*float64(score)/float64(problem.IoScore)))
		}
		judgeScore, oiRank = &score, &rank
	}

	// 与 Java 版 JudgeContext.Judge 一致：judge 的耗时/内存按倍率后的题目限制钳制
	judgeTime, judgeMem := maxTimeMs, maxMemKB
	if judgeTime > timeLimit {
		judgeTime = timeLimit
	}
	if judgeMem > memLimit*1024 {
		judgeMem = memLimit * 1024
	}

	// Java 只在 CE/SE/RE/SubmittedFailed 时写 error_message，其余状态保持 NULL
	var judgeErr *string
	switch overall {
	case StatusCE, StatusSE, StatusRE:
		judgeErr = &errMsg
	}
	if err := store.UpdateJudge(ctx, p.db, submitID, overall, judgeErr, judgeTime, judgeMem, p.cfg.ServerName, judgeScore, oiRank); err != nil {
		log.Printf("[Judge] 提交 %d 写 judge 失败: %v", submitID, err)
		return err
	}
	log.Printf("[Judge] 提交 %d pid=%d 语言=%s 结果=%d 用例=%d 耗时=%dms 内存=%dKB",
		submitID, pid, j.Language, overall, len(rows), judgeTime, judgeMem)
	return nil
}

// compile 调用沙箱编译，成功返回可执行文件 fileId；编译失败返回 CE 信息。
func (p *Pipeline) compile(ctx context.Context, spec *language.Spec, code string) (string, string, error) {
	return p.compileWithExtra(ctx, spec, code, nil)
}

// compileWithExtra 支持在线自测的额外文件（对齐 Java Compiler.compile 的 extraFiles）。
func (p *Pipeline) compileWithExtra(ctx context.Context, spec *language.Spec, code string,
	extra map[string]string) (string, string, error) {
	empty := ""
	cmd := &sandbox.Cmd{
		Args: spec.Expand(spec.Compile.Command, spec.SrcPath, spec.ExePath),
		Env:  language.Envs(spec.Compile.Env),
		Files: []*sandbox.File{
			{Content: &empty},
			// 注意：此版本 go-judge 要求带 name 的文件必须同时给 max，否则报 "file is not valid for cmd"
			{Name: "stdout", Max: maxOutputBytes},
			{Name: "stderr", Max: maxOutputBytes},
		},
		CPULimit:      spec.Compile.CPUTime().Nanoseconds(),
		ClockLimit:    spec.Compile.RealTime().Nanoseconds(),
		MemoryLimit:   spec.Compile.MemoryBytes(),
		ProcLimit:     maxProcessNumber,
		StackLimit:    256 << 20,
		CopyIn:        map[string]*sandbox.File{spec.SrcPath: {Content: &code}},
		CopyOut:       []string{"stdout", "stderr"},
		CopyOutCached: []string{spec.ExePath},
	}
	for name, content := range extra {
		if name == "" || content == "" {
			continue
		}
		body := content
		cmd.CopyIn[name] = &sandbox.File{Content: &body}
	}

	res, err := p.sb.Run(ctx, &sandbox.Request{Cmd: []*sandbox.Cmd{cmd}})
	if err != nil {
		return "", "", err
	}
	if len(res) == 0 {
		return "", "", errors.New("沙箱编译无返回结果")
	}
	r := res[0]
	if mapSandboxStatus(r.Status) != StatusAC {
		msg := mergeNonEmptyStrings(r.Files["stdout"], r.Files["stderr"])
		if msg == "" {
			msg = "编译失败：" + r.Status + "\n"
		}
		return "", msg, nil
	}
	fileID := r.FileIDs[spec.ExePath]
	if fileID == "" {
		return "", "Executable file not found.\n" + r.Files["stderr"], nil
	}
	return fileID, "", nil
}

// runCase 在沙箱中运行单个测试点。
func (p *Pipeline) runCase(ctx context.Context, spec *language.Spec, fileID, inlineSrc string,
	c testcase.Case, testTime int64, memLimit, stackLimit int,
	useFileIO bool, ioRead, ioWrite string) (sandbox.Result, error) {

	exeFile := &sandbox.File{FileID: fileID}
	if fileID == "" {
		src := inlineSrc
		exeFile = &sandbox.File{Content: &src}
	}

	cmd := &sandbox.Cmd{
		Args:        spec.Expand(spec.Run.Command, spec.SrcPath, spec.ExePath),
		Env:         language.Envs(spec.Run.Env),
		CPULimit:    testTime * 1e6,
		ClockLimit:  testTime * 3 * 1e6,
		MemoryLimit: int64(memLimit+100) << 20,
		ProcLimit:   maxProcessNumber,
		StackLimit:  int64(stackLimit) << 20,
		CopyIn:      map[string]*sandbox.File{spec.ExePath: exeFile},
	}
	if useFileIO {
		// 对齐 Java：文件 IO 时 files 只有 stderr，测试输入通过 copyIn 注入，输出文件可选 copyOut
		cmd.Files = []*sandbox.File{{Name: "stderr", Max: maxStderrBytes}}
		cmd.CopyIn[ioRead] = &sandbox.File{Src: c.InputPath}
		cmd.CopyOut = []string{"stderr", ioWrite + "?"}
	} else {
		cmd.Files = []*sandbox.File{
			{Src: c.InputPath},
			{Name: "stdout", Max: maxOutputBytes},
			{Name: "stderr", Max: maxStderrBytes},
		}
		cmd.CopyOut = []string{"stderr", "stdout"}
	}
	res, err := p.sb.Run(ctx, &sandbox.Request{Cmd: []*sandbox.Cmd{cmd}})
	if err != nil {
		return sandbox.Result{}, err
	}
	if len(res) == 0 {
		return sandbox.Result{}, errors.New("沙箱运行无返回结果")
	}
	return res[0], nil
}

// evaluate 对齐 Java 版 DefaultJudge / SpecialJudge 的 checkResult。
func (p *Pipeline) evaluate(ctx context.Context, r sandbox.Result, c testcase.Case, problem *dto.Problem,
	timeLimit, memLimit int, spjSpec *language.Spec, spjExe string) (int, string, *float64) {
	outName := "stdout"
	if problem.IsFileIO {
		outName = problem.IoWriteFileName
	}
	out := r.Files[outName]
	status := mapSandboxStatus(r.Status)

	if status == StatusAC {
		timeMs := int(r.Time / 1e6)
		memKB := int(r.Memory / 1024)
		if timeMs > timeLimit {
			return StatusTLE, "", nil
		}
		if memKB > memLimit*1024 {
			return StatusMLE, "", nil
		}
		if spjSpec != nil {
			return p.checkSPJ(ctx, spjSpec, problem, c, out, spjExe)
		}
		exp, err := LoadExpected(c.OutputPath)
		if err != nil {
			return StatusSE, "读取标准输出失败: " + err.Error(), nil
		}
		return CompareOutput(out, problem.IsRemoveEndBlank, exp), "", nil
	}
	if status == StatusTLE {
		return StatusTLE, "", nil
	}
	if r.ExitStatus != 0 {
		msg := fmt.Sprintf("The program return exit status code: %d", r.ExitStatus)
		if r.ExitStatus < len(signals) && r.ExitStatus > 0 {
			msg += fmt.Sprintf(" (%s)", signalName(r.ExitStatus))
		}
		return StatusRE, msg + "\n", nil
	}
	if r.Status == "Output Limit Exceeded" {
		return StatusRE, "The output character length of the program exceeds the limit", nil
	}
	return status, "", nil
}

// CompileSPJ 特判程序编译（/compile-spj）。
func (p *Pipeline) CompileSPJ(ctx context.Context, req *dto.CompileDTO) error {
	spec, err := language.Get("SPJ-" + req.Language)
	if err != nil {
		return err
	}
	var pid int64
	if req.Pid != nil {
		pid = *req.Pid
	}
	return p.compileSPJ(ctx, spec, req.Code, pid, req.ExtraFiles)
}

// CompileInteractive 交互程序编译（/compile-interactive）。
func (p *Pipeline) CompileInteractive(ctx context.Context, req *dto.CompileDTO) error {
	spec, err := language.Get("INTERACTIVE-" + req.Language)
	if err != nil {
		return err
	}
	var pid int64
	if req.Pid != nil {
		pid = *req.Pid
	}
	return p.compileInteractive(ctx, spec, req.Code, pid, req.ExtraFiles)
}

// parseExtraFile 解析题目附加文件 JSON。
func parseExtraFile(s string) map[string]string {
	if strings.TrimSpace(s) == "" {
		return nil
	}
	m := map[string]string{}
	if err := json.Unmarshal([]byte(s), &m); err != nil {
		return nil
	}
	return m
}

// isCStyle 对齐 Java 版：只有 .c / .cpp 语言不享受 2 倍时限/内存。
func isCStyle(srcPath string) bool {
	return strings.HasSuffix(srcPath, ".c") || strings.HasSuffix(srcPath, ".cpp")
}

func msgPtr(s string) *string { return &s }

// mergeNonEmptyStrings 对齐 Java JudgeStrategy.mergeNonEmptyStrings：
// 非空片段各自追加一个换行，单段最多 1MB。
func mergeNonEmptyStrings(parts ...string) string {
	var b strings.Builder
	for _, part := range parts {
		if part == "" {
			continue
		}
		if len(part) > 1024*1024 {
			part = part[:1024*1024]
		}
		b.WriteString(part)
		b.WriteString("\n")
	}
	return b.String()
}

// groupCases 按 groupNum 首次出现顺序分组（对齐 Java 的 LinkedHashMap）。
func groupCases(cases []testcase.Case) [][]testcase.Case {
	order := make([]int, 0)
	groups := map[int][]testcase.Case{}
	for _, c := range cases {
		if _, ok := groups[c.GroupNum]; !ok {
			order = append(order, c.GroupNum)
		}
		groups[c.GroupNum] = append(groups[c.GroupNum], c)
	}
	out := make([][]testcase.Case, 0, len(order))
	for _, g := range order {
		out = append(out, groups[g])
	}
	return out
}

// sumGroupMin 对齐 computeResultInfo 的 subtask_lowest：每组取最低分再求和。
func sumGroupMin(rows []store.JudgeCaseRow) int {
	order := make([]int64, 0)
	mins := map[int64]int{}
	for _, r := range rows {
		if !r.Score.Valid {
			continue
		}
		g, v := r.GroupNum.Int64, int(r.Score.Int64)
		if cur, ok := mins[g]; !ok {
			order = append(order, g)
			mins[g] = v
		} else if v < cur {
			mins[g] = v
		}
	}
	sum := 0
	for _, g := range order {
		sum += mins[g]
	}
	return sum
}

// sumGroupAverage 对齐 computeResultInfo 的 subtask_average：每组四舍五入取平均再求和。
func sumGroupAverage(rows []store.JudgeCaseRow) int {
	type acc struct{ n, sum int }
	order := make([]int64, 0)
	m := map[int64]*acc{}
	for _, r := range rows {
		if !r.Score.Valid {
			continue
		}
		g := r.GroupNum.Int64
		a, ok := m[g]
		if !ok {
			a = &acc{}
			m[g] = a
			order = append(order, g)
		}
		a.n++
		a.sum += int(r.Score.Int64)
	}
	sum := 0
	for _, g := range order {
		a := m[g]
		if a.n > 0 {
			sum += int(math.Round(float64(a.sum) / float64(a.n)))
		}
	}
	return sum
}
