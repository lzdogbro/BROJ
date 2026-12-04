package judge

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"strconv"
	"strings"

	"github.com/broj/judge-go/internal/dto"
	"github.com/broj/judge-go/internal/language"
	"github.com/broj/judge-go/internal/sandbox"
	"github.com/broj/judge-go/internal/testcase"
)

// ensureInteractive 检查 /judge/interactive/<pid>/ 下的可执行文件与 version，缺失或版本不符时现场编译。
func (p *Pipeline) ensureInteractive(ctx context.Context, problem *dto.Problem) (*language.Spec, string, error) {
	spec, err := language.Get("INTERACTIVE-" + problem.SpjLanguage)
	if err != nil {
		return nil, "", err
	}
	dir := filepath.Join(p.cfg.InteractiveDir, strconv.FormatInt(problem.ID, 10))
	exePath := filepath.Join(dir, spec.ExePath)
	versionPath := filepath.Join(dir, "version")

	if fileExists(exePath) {
		if raw, err := os.ReadFile(versionPath); err == nil && string(raw) == problem.CaseVersion {
			return spec, exePath, nil
		}
	}
	if strings.TrimSpace(problem.SpjCode) == "" {
		return nil, "", fmt.Errorf("题号 %d 没有交互程序代码", problem.ID)
	}
	if err := p.compileInteractive(ctx, spec, problem.SpjCode, problem.ID, parseExtraFile(problem.JudgeExtraFile)); err != nil {
		msg := err.Error()
		if msg == "" {
			msg = "交互程序编译失败"
		}
		return nil, "", fmt.Errorf("%s", msg)
	}
	if err := os.WriteFile(versionPath, []byte(problem.CaseVersion), 0644); err != nil {
		return nil, "", fmt.Errorf("写入交互程序版本文件失败: %w", err)
	}
	return spec, exePath, nil
}

// runInteractiveCase 对齐 SandboxRun.interactTestCase + InteractiveJudge.checkMultipleResult。
func (p *Pipeline) runInteractiveCase(ctx context.Context, userSpec, interSpec *language.Spec,
	problem *dto.Problem, c testcase.Case, fileID, inlineSrc string,
	testTime int64, timeLimit, memLimit int, interExe string) (caseResult, error) {

	pid := strconv.FormatInt(problem.ID, 10)
	inputName := pid + "_input"
	userOutName := pid + "_user_output"
	ansName := pid + "_output"

	exeFile := &sandbox.File{FileID: fileID}
	if fileID == "" {
		src := inlineSrc
		exeFile = &sandbox.File{Content: &src}
	}

	userCmd := &sandbox.Cmd{
		Args: userSpec.Expand(userSpec.Run.Command, userSpec.SrcPath, userSpec.ExePath),
		Env:  language.Envs(userSpec.Run.Env),
		Files: []*sandbox.File{
			nil,
			nil,
			{Name: "stderr", Max: maxOutputBytes},
		},
		CPULimit:    testTime * 1e6,
		ClockLimit:  testTime * 3 * 1e6,
		MemoryLimit: int64(memLimit+100) << 20,
		ProcLimit:   maxProcessNumber,
		StackLimit:  int64(problem.StackLimit) << 20,
		CopyIn:      map[string]*sandbox.File{userSpec.ExePath: exeFile},
	}

	cmdStr := interSpec.Run.Command
	cmdStr = strings.ReplaceAll(cmdStr, "{std_input}", "/w/"+inputName)
	cmdStr = strings.ReplaceAll(cmdStr, "{user_output}", "/w/"+userOutName)
	cmdStr = strings.ReplaceAll(cmdStr, "{std_output}", "/w/"+ansName)

	interCmd := &sandbox.Cmd{
		Args: interSpec.Expand(cmdStr, interSpec.SrcPath, interSpec.ExePath),
		Env:  language.Envs(interSpec.Run.Env),
		Files: []*sandbox.File{
			nil,
			nil,
			{Name: "stderr", Max: maxOutputBytes},
		},
		CPULimit:    testTime * 2 * 1e6,
		ClockLimit:  testTime * 6 * 1e6,
		MemoryLimit: int64(memLimit+100) << 21,
		ProcLimit:   maxProcessNumber,
		StackLimit:  128 << 20,
		CopyIn: map[string]*sandbox.File{
			interSpec.ExePath: {Src: interExe},
			inputName:         {Src: c.InputPath},
			ansName:           {Src: c.OutputPath},
		},
		CopyOut: []string{userOutName},
	}

	req := &sandbox.Request{
		Cmd: []*sandbox.Cmd{userCmd, interCmd},
		PipeMapping: []sandbox.PipeMap{
			{
				In:    sandbox.PipeIndex{Index: 0, FD: 1},
				Out:   sandbox.PipeIndex{Index: 1, FD: 0},
				Max:   maxOutputBytes,
				Proxy: true,
				Name:  "stdout",
			},
			{
				In:    sandbox.PipeIndex{Index: 1, FD: 1},
				Out:   sandbox.PipeIndex{Index: 0, FD: 0},
				Max:   maxOutputBytes,
				Proxy: true,
				Name:  "stdout",
			},
		},
	}

	res, err := p.sb.Run(ctx, req)
	if err != nil {
		return caseResult{}, err
	}
	if len(res) < 2 {
		return caseResult{}, fmt.Errorf("沙箱运行交互题返回结果不足")
	}
	return evaluateInteractive(res[0], res[1], timeLimit, memLimit), nil
}

// evaluateInteractive 对齐 InteractiveJudge.checkMultipleResult。
func evaluateInteractive(user, inter sandbox.Result, timeLimit, memLimit int) caseResult {
	out := caseResult{
		timeMs: int(user.Time / 1e6),
		memKB:  int(user.Memory / 1024),
	}

	if out.timeMs > timeLimit {
		out.status = StatusTLE
		return out
	}
	if out.memKB > memLimit*1024 {
		out.status = StatusMLE
		return out
	}

	// 用户进程异常退出；13 = SIGPIPE，交互程序正常退出时用户被 SIGPIPE 不算 RE
	if (user.ExitStatus != 0 && user.ExitStatus != 13) || (user.ExitStatus == 13 && inter.ExitStatus == 0) {
		msg := fmt.Sprintf("The program return exit status code: %d", user.ExitStatus)
		if user.ExitStatus < len(signals) && user.ExitStatus > 0 {
			msg += fmt.Sprintf(" (%s)", signalName(user.ExitStatus))
		}
		out.status = StatusRE
		out.errMsg = msg + "\n"
		return out
	}

	ir := collectSPJResult(inter)
	out.status = spjStatus(ir.code)
	out.pct = ir.percentage
	out.errMsg = ir.errMsg
	if out.errMsg != "" {
		out.errMsg += " "
	}
	if inter.ExitStatus != 0 && inter.Files["stderr"] != "" {
		out.errMsg += fmt.Sprintf("Interactive program exited with code: %d", inter.ExitStatus)
	}
	return out
}
