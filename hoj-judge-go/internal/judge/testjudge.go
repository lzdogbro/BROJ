package judge

import (
	"context"
	"fmt"
	"strings"

	"github.com/broj/judge-go/internal/dto"
	"github.com/broj/judge-go/internal/language"
	"github.com/broj/judge-go/internal/sandbox"
)

const (
	testStdoutKeep = 1000
	testMaxOutput  = int64(32 << 20)
	testOops       = "Oops, something has gone wrong with the judgeServer. Please report this to administrator."
)

// TestJudge 在线自测：编译 → 单测试点运行 → 与期望输出比对，不写库。
// 对齐 JudgeStrategy.testJudge + TestJudge.checkResult。
func (p *Pipeline) TestJudge(ctx context.Context, req *dto.TestJudgeReq) (*dto.TestJudgeRes, error) {
	spec, err := language.Get(req.Language)
	if err != nil {
		return testJudgeFail(StatusCE, testOops), nil
	}

	// 与 Java 版 JudgeContext.testJudge 一致：非 C/C++ 语言时限/内存 ×2
	timeLimit, memLimit := *req.TimeLimit, *req.MemoryLimit
	if !isCStyle(spec.SrcPath) {
		timeLimit *= 2
		memLimit *= 2
	}

	var fileID, inlineSrc string
	if strings.TrimSpace(spec.Compile.Command) != "" {
		var ceMsg string
		fileID, ceMsg, err = p.compileWithExtra(ctx, spec, req.Code, req.ExtraFile)
		if err != nil {
			return testJudgeFail(StatusCE, testOops), nil
		}
		if fileID == "" {
			return testJudgeFail(StatusCE, ceMsg), nil
		}
		defer p.sb.DeleteFile(context.Background(), fileID)
	} else {
		inlineSrc = req.Code
	}

	input := req.TestCaseInput + "\n"
	maxOutput := int64(len(req.TestCaseInput) * 2)
	if maxOutput < testMaxOutput {
		maxOutput = testMaxOutput
	}

	res, err := p.runTest(ctx, spec, fileID, inlineSrc, req, input, maxOutput, timeLimit, memLimit)
	if err != nil {
		return testJudgeFail(StatusCE, testOops), nil
	}
	return testJudgeResult(res, req, timeLimit, memLimit), nil
}

func (p *Pipeline) runTest(ctx context.Context, spec *language.Spec, fileID, inlineSrc string,
	req *dto.TestJudgeReq, input string, maxOutput int64, timeLimit, memLimit int) (sandbox.Result, error) {

	exeFile := &sandbox.File{FileID: fileID}
	if fileID == "" {
		src := inlineSrc
		exeFile = &sandbox.File{Content: &src}
	}

	testTime := int64(timeLimit) + 200
	cmd := &sandbox.Cmd{
		Args:        spec.Expand(spec.Run.Command, spec.SrcPath, spec.ExePath),
		Env:         language.Envs(spec.Run.Env),
		CPULimit:    testTime * 1e6,
		ClockLimit:  testTime * 3 * 1e6,
		MemoryLimit: int64(memLimit+100) << 20,
		ProcLimit:   maxProcessNumber,
		StackLimit:  int64(*req.StackLimit) << 20,
		CopyIn:      map[string]*sandbox.File{spec.ExePath: exeFile},
	}
	if req.IsFileIO {
		cmd.Files = []*sandbox.File{{Name: "stderr", Max: maxStderrBytes}}
		if req.IoReadFileName != "" {
			cmd.CopyIn[req.IoReadFileName] = &sandbox.File{Content: &input}
		}
		cmd.CopyOut = []string{"stderr", req.IoWriteFileName + "?"}
	} else {
		cmd.Files = []*sandbox.File{
			{Content: &input},
			{Name: "stdout", Max: maxOutput},
			{Name: "stderr", Max: maxStderrBytes},
		}
		cmd.CopyOut = []string{"stderr", "stdout"}
	}

	res, err := p.sb.Run(ctx, &sandbox.Request{Cmd: []*sandbox.Cmd{cmd}})
	if err != nil {
		return sandbox.Result{}, err
	}
	if len(res) == 0 {
		return sandbox.Result{}, fmt.Errorf("沙箱运行无返回结果")
	}
	return res[0], nil
}

// testJudgeResult 对齐 TestJudge.checkResult：注意它与普通判题不同，
// RE 文案是 "ExitCode: ..."，且最后会把沙箱 stderr 追加到错误信息里。
func testJudgeResult(r sandbox.Result, req *dto.TestJudgeReq, timeLimit, memLimit int) *dto.TestJudgeRes {
	outName := "stdout"
	if req.IsFileIO {
		outName = req.IoWriteFileName
	}
	out := r.Files[outName]
	status := mapSandboxStatus(r.Status)
	timeMs := int64(r.Time / 1e6)
	memKB := int64(r.Memory / 1024)
	errMsg := ""

	if status == StatusAC {
		switch {
		case timeMs > int64(timeLimit):
			status = StatusTLE
		case memKB > int64(memLimit)*1024:
			status = StatusMLE
		case req.ExpectedOutput != nil:
			want := *req.ExpectedOutput
			if req.IsRemoveEndBlank {
				if rtrim(out) != rtrim(want) {
					status = StatusWA
				}
			} else if out != want {
				status = StatusWA
			}
		}
	} else if status == StatusTLE {
		// 保持 TLE
	} else if r.ExitStatus != 0 {
		status = StatusRE
		if r.ExitStatus < len(signals) && r.ExitStatus > 0 {
			errMsg = fmt.Sprintf("ExitCode: %d (%s)\n", r.ExitStatus, signalName(r.ExitStatus))
		} else {
			errMsg = fmt.Sprintf("ExitCode: %d\n", r.ExitStatus)
		}
	} else if r.Status == "Output Limit Exceeded" {
		errMsg = "The output character length of the program exceeds the limit"
	}

	if stderr := r.Files["stderr"]; stderr != "" {
		errMsg += stderr
	}
	if len(errMsg) > 1024*1024 {
		errMsg = errMsg[:1024*1024]
	}

	stdout := out
	if rs := []rune(stdout); len(rs) > testStdoutKeep {
		stdout = string(rs[:testStdoutKeep]) + "..."
	}

	return &dto.TestJudgeRes{
		Status: status,
		Time:   timeMs,
		Memory: memKB,
		Stdout: stdout,
		Stderr: errMsg,
	}
}

func testJudgeFail(status int, stderr string) *dto.TestJudgeRes {
	return &dto.TestJudgeRes{Status: status, Time: 0, Memory: 0, Stderr: stderr}
}
