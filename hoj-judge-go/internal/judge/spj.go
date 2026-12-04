package judge

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"

	"github.com/broj/judge-go/internal/dto"
	"github.com/broj/judge-go/internal/language"
	"github.com/broj/judge-go/internal/sandbox"
	"github.com/broj/judge-go/internal/testcase"
)

// SPJ 结果码，对齐 AbstractJudge 的常量。
const (
	spjPC    = 99
	spjAC    = 100
	spjPE    = 101
	spjWA    = 102
	spjError = 103
)

// SPJ 运行限额，对齐 SandboxRun.spjCheckResult（与题目限制无关）。
const (
	spjCPUTime   int64 = 16 * 1000 * 1000 * 1000
	spjClockTime int64 = 48 * 1000 * 1000 * 1000
	spjMemory    int64 = 512 << 20
	spjStack     int64 = 128 << 20
	spjOutBytes  int64 = 16 << 20
)

var partiallyCorrectRe = regexp.MustCompile(`(?s)partially correct \((.*?)\) `)

// spjResult SPJ 程序的返回结果。
type spjResult struct {
	code       int
	percentage *float64
	errMsg     string
}

// spjCompileError 编译失败。msg 对齐 Java：控制器只返回 stderr。
type spjCompileError struct {
	stdout string
	stderr string
}

func (e *spjCompileError) Error() string { return e.stderr }

// ensureSPJ 检查 /judge/spj/<pid>/ 下的可执行文件与 version，缺失或版本不符时现场编译。
func (p *Pipeline) ensureSPJ(ctx context.Context, problem *dto.Problem) (*language.Spec, string, error) {
	spec, err := language.Get("SPJ-" + problem.SpjLanguage)
	if err != nil {
		return nil, "", err
	}
	dir := filepath.Join(p.cfg.SPJDir, strconv.FormatInt(problem.ID, 10))
	exePath := filepath.Join(dir, spec.ExePath)
	versionPath := filepath.Join(dir, "version")

	if fileExists(exePath) {
		if raw, err := os.ReadFile(versionPath); err == nil && string(raw) == problem.CaseVersion {
			return spec, exePath, nil
		}
	}
	if strings.TrimSpace(problem.SpjCode) == "" {
		return nil, "", fmt.Errorf("题号 %d 没有 SPJ 代码", problem.ID)
	}
	if err := p.compileSPJ(ctx, spec, problem.SpjCode, problem.ID, parseExtraFile(problem.JudgeExtraFile)); err != nil {
		msg := err.Error()
		if msg == "" {
			msg = "SPJ 代码编译失败"
		}
		return nil, "", fmt.Errorf("%s", msg)
	}
	if err := os.WriteFile(versionPath, []byte(problem.CaseVersion), 0644); err != nil {
		return nil, "", fmt.Errorf("写入 SPJ 版本文件失败: %w", err)
	}
	return spec, exePath, nil
}

// compileSPJ 编译 SPJ 程序。pid>0 时把容器 /w 整目录 dump 到 /judge/spj/<pid>。
func (p *Pipeline) compileSPJ(ctx context.Context, spec *language.Spec, code string, pid int64,
	extra map[string]string) error {
	dir := ""
	if pid > 0 {
		dir = filepath.Join(p.cfg.SPJDir, strconv.FormatInt(pid, 10))
	}
	return p.compileProgram(ctx, spec, code, dir, extra)
}

// compileInteractive 编译交互程序。pid>0 时把容器 /w 整目录 dump 到 /judge/interactive/<pid>。
func (p *Pipeline) compileInteractive(ctx context.Context, spec *language.Spec, code string, pid int64,
	extra map[string]string) error {
	dir := ""
	if pid > 0 {
		dir = filepath.Join(p.cfg.InteractiveDir, strconv.FormatInt(pid, 10))
	}
	return p.compileProgram(ctx, spec, code, dir, extra)
}

// compileProgram 编译 SPJ / 交互程序，outDir 非空时导出容器 /w 内容。
func (p *Pipeline) compileProgram(ctx context.Context, spec *language.Spec, code, outDir string,
	extra map[string]string) error {
	empty := ""
	cmd := &sandbox.Cmd{
		Args: spec.Expand(spec.Compile.Command, spec.SrcPath, spec.ExePath),
		Env:  language.Envs(spec.Compile.Env),
		Files: []*sandbox.File{
			{Content: &empty},
			{Name: "stdout", Max: maxOutputBytes},
			{Name: "stderr", Max: maxOutputBytes},
		},
		CPULimit:    spec.Compile.CPUTime().Nanoseconds(),
		ClockLimit:  spec.Compile.RealTime().Nanoseconds(),
		MemoryLimit: spec.Compile.MemoryBytes(),
		ProcLimit:   maxProcessNumber,
		StackLimit:  256 << 20,
		CopyIn:      map[string]*sandbox.File{spec.SrcPath: {Content: &code}},
		CopyOut:     []string{"stdout", "stderr"},
	}
	for name, content := range extra {
		if name == "" || content == "" {
			continue
		}
		body := content
		cmd.CopyIn[name] = &sandbox.File{Content: &body}
	}
	if outDir != "" {
		if err := os.MkdirAll(outDir, 0755); err != nil {
			return fmt.Errorf("创建程序产物目录失败: %w", err)
		}
		cmd.CopyOutDir = outDir
	}

	res, err := p.sb.Run(ctx, &sandbox.Request{Cmd: []*sandbox.Cmd{cmd}})
	if err != nil {
		return err
	}
	if len(res) == 0 {
		return fmt.Errorf("沙箱编译无返回结果")
	}
	r := res[0]
	if mapSandboxStatus(r.Status) != StatusAC {
		return &spjCompileError{stdout: r.Files["stdout"], stderr: r.Files["stderr"]}
	}
	return nil
}

// checkSPJ 用户程序 AC 后运行 SPJ，返回状态、错误信息和部分分比例。
func (p *Pipeline) checkSPJ(ctx context.Context, spec *language.Spec, problem *dto.Problem,
	c testcase.Case, userOut, exePath string) (int, string, *float64) {
	res, err := p.runSPJ(ctx, spec, problem, c, userOut, exePath)
	if err != nil {
		return StatusSE, "SPJ 运行异常: " + err.Error(), nil
	}
	msg := res.errMsg
	if msg != "" {
		msg += " "
	}
	return spjStatus(res.code), msg, res.percentage
}

// runSPJ 对齐 SandboxRun.spjCheckResult。
func (p *Pipeline) runSPJ(ctx context.Context, spec *language.Spec, problem *dto.Problem,
	c testcase.Case, userOut, exePath string) (spjResult, error) {
	pid := strconv.FormatInt(problem.ID, 10)
	inputName := pid + "_input"
	userOutName := pid + "_user_output"
	ansName := pid + "_output"

	cmdStr := spec.Run.Command
	cmdStr = strings.ReplaceAll(cmdStr, "{std_input}", "/w/"+inputName)
	cmdStr = strings.ReplaceAll(cmdStr, "{user_output}", "/w/"+userOutName)
	cmdStr = strings.ReplaceAll(cmdStr, "{std_output}", "/w/"+ansName)

	empty := ""
	cmd := &sandbox.Cmd{
		Args: spec.Expand(cmdStr, spec.SrcPath, spec.ExePath),
		Env:  language.Envs(spec.Run.Env),
		Files: []*sandbox.File{
			{Content: &empty},
			{Name: "stdout", Max: spjOutBytes},
			{Name: "stderr", Max: spjOutBytes},
		},
		CPULimit:    spjCPUTime,
		ClockLimit:  spjClockTime,
		MemoryLimit: spjMemory,
		ProcLimit:   maxProcessNumber,
		StackLimit:  spjStack,
		CopyIn: map[string]*sandbox.File{
			spec.ExePath: {Src: exePath},
			inputName:    {Src: c.InputPath},
			userOutName:  {Content: &userOut},
			ansName:      {Src: c.OutputPath},
		},
		CopyOut: []string{"stdout", "stderr"},
	}
	res, err := p.sb.Run(ctx, &sandbox.Request{Cmd: []*sandbox.Cmd{cmd}})
	if err != nil {
		return spjResult{}, err
	}
	if len(res) == 0 {
		return spjResult{}, fmt.Errorf("沙箱运行 SPJ 无返回结果")
	}
	return collectSPJResult(res[0]), nil
}

// collectSPJResult 对齐 SpecialJudge.spjRunAndCheckResult。
func collectSPJResult(r sandbox.Result) spjResult {
	stderr := r.Files["stderr"]
	stdout := r.Files["stdout"]
	res := spjResult{errMsg: stderr}

	switch mapSandboxStatus(r.Status) {
	case StatusAC:
		if r.ExitStatus == 0 {
			res.code = spjAC
		} else {
			res.code = r.ExitStatus
		}
	case StatusRE:
		switch r.ExitStatus {
		case spjAC, spjWA, spjPE, spjError:
			res.code = r.ExitStatus
		case spjPC:
			res.code = spjPC
			if v, ok := parseNumber(stdout); ok {
				pct := v / 100
				if pct == 1 {
					res.code = spjAC
				} else {
					res.percentage = &pct
				}
			}
		default:
			if stderr != "" {
				res = parseTestLibErr(stderr)
			} else {
				res.code = spjError
			}
		}
	default:
		res.code = spjError
	}
	return res
}

// parseTestLibErr 按 testlib 的 stderr 文案前缀判定结果。
func parseTestLibErr(msg string) spjResult {
	output := truncateRunes(msg, 1024)
	res := spjResult{code: spjError, errMsg: output}

	switch {
	case strings.HasPrefix(output, "ok "):
		res.code = spjAC
		res.errMsg = splitSecond(output, "ok ")
	case strings.HasPrefix(output, "wrong answer "):
		res.code = spjWA
		res.errMsg = splitSecond(output, "wrong answer ")
	case strings.HasPrefix(output, "wrong output format "):
		res.code = spjWA
		res.errMsg = "May be output presentation error. " + splitSecond(output, "wrong output format")
	case strings.HasPrefix(output, "partially correct "):
		res.code = spjPC
		res.errMsg = splitSecond(output, "partially correct ")
		pct := 0.0
		if m := partiallyCorrectRe.FindStringSubmatch(output); m != nil {
			if n, err := strconv.Atoi(m[1]); err == nil {
				pct = float64(n) / 100
			}
		}
		res.percentage = &pct
	case strings.HasPrefix(output, "points "):
		res.code = spjPC
		rest := splitSecond(output, "points ")
		num := strings.SplitN(rest, " ", 2)[0]
		if pct, err := strconv.ParseFloat(num, 64); err == nil {
			pct /= 100
			if pct == 1 {
				res.code = spjAC
			} else {
				res.percentage = &pct
			}
			res.errMsg = truncateRunes(rest, 1024)
		}
	case strings.HasPrefix(output, "FAIL "):
		res.code = spjError
		res.errMsg = splitSecond(output, "FAIL ")
	}
	return res
}

// spjStatus SPJ 结果码 → 判题状态。
func spjStatus(code int) int {
	switch code {
	case spjAC:
		return StatusAC
	case spjWA:
		return StatusWA
	case spjPE:
		return StatusPE
	case spjPC:
		return StatusPA
	default:
		return StatusSE
	}
}

// splitSecond 模拟 Java String.split(sep)[1]：取第一个分隔符之后、第二个分隔符之前的内容。
func splitSecond(s, sep string) string {
	parts := strings.SplitN(s, sep, 3)
	if len(parts) < 2 {
		return ""
	}
	return parts[1]
}

func truncateRunes(s string, n int) string {
	rs := []rune(s)
	if len(rs) <= n {
		return s
	}
	return string(rs[:n])
}

// parseNumber 近似 Hutool NumberUtil.isNumber：能完整解析为浮点数即视为数字。
func parseNumber(s string) (float64, bool) {
	v, err := strconv.ParseFloat(strings.TrimSpace(s), 64)
	if err != nil {
		return 0, false
	}
	return v, true
}

func fileExists(path string) bool {
	st, err := os.Stat(path)
	return err == nil && !st.IsDir()
}
