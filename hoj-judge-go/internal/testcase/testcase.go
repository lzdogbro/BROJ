package testcase

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
)

// Case 单个测试点。
type Case struct {
	Num        int
	InputPath  string
	OutputPath string
	CaseID     int64
	HasCaseID  bool
	Score      int
	GroupNum   int
}

// Data 题目测试数据。
type Data struct {
	Cases         []Case
	JudgeCaseMode string // info 里的 judgeCaseMode，缺省 default
}

// infoFile 对齐 Java 的 info JSON（只有判题用到的字段）。
type infoFile struct {
	JudgeCaseMode string `json:"judgeCaseMode"`
	TestCases     []struct {
		CaseID     *int64 `json:"caseId"`
		Score      *int   `json:"score"`
		GroupNum   *int   `json:"groupNum"`
		InputName  string `json:"inputName"`
		OutputName string `json:"outputName"`
	} `json:"testCases"`
}

// Scan 读取 /judge/test_case/problem_<pid>/ 的测试点。
// 优先按 info 文件的顺序与元数据（与 Java 一致），info 不可用时退回扫描 N.in / N.out。
func Scan(dir string, pid int64) (*Data, error) {
	base := filepath.Join(dir, fmt.Sprintf("problem_%d", pid))
	// info 存在且能解析时以它为准；解析成功但没有有效测试点要报错，
	// 不能悄悄回退去扫文件名（否则 inputName 为空等脏数据会被误判）。
	if d, err := scanInfo(base); err == nil {
		if len(d.Cases) == 0 {
			return nil, fmt.Errorf("题号 %d 的 info 中没有有效测试点（目录 %s）", pid, base)
		}
		return d, nil
	}
	cases, err := scanFiles(base)
	if err != nil {
		return nil, fmt.Errorf("题号 %d 没有找到可用的测试数据（目录 %s）", pid, base)
	}
	return &Data{Cases: cases, JudgeCaseMode: "default"}, nil
}

func scanInfo(base string) (*Data, error) {
	raw, err := os.ReadFile(filepath.Join(base, "info"))
	if err != nil {
		return nil, err
	}
	var info infoFile
	if err := json.Unmarshal(raw, &info); err != nil {
		return nil, err
	}
	d := &Data{JudgeCaseMode: info.JudgeCaseMode}
	if d.JudgeCaseMode == "" {
		d.JudgeCaseMode = "default"
	}
	for i, tc := range info.TestCases {
		if tc.InputName == "" || tc.OutputName == "" {
			continue
		}
		c := Case{
			Num:        i + 1,
			InputPath:  filepath.Join(base, tc.InputName),
			OutputPath: filepath.Join(base, tc.OutputName),
			GroupNum:   1,
		}
		if tc.CaseID != nil {
			c.CaseID, c.HasCaseID = *tc.CaseID, true
		}
		if tc.Score != nil {
			c.Score = *tc.Score
		}
		if tc.GroupNum != nil {
			c.GroupNum = *tc.GroupNum
		}
		d.Cases = append(d.Cases, c)
	}
	return d, nil
}

// scanFiles 兼容没有 info 的老数据：扫描 N.in / N.out 配对。
func scanFiles(base string) ([]Case, error) {
	entries, err := os.ReadDir(base)
	if err != nil {
		return nil, err
	}

	type pair struct{ in, out string }
	pairs := map[int]*pair{}
	for _, e := range entries {
		if e.IsDir() {
			continue
		}
		name := e.Name()
		ext := strings.ToLower(filepath.Ext(name))
		if ext != ".in" && ext != ".out" && ext != ".ans" {
			continue
		}
		num, err := strconv.Atoi(strings.TrimSuffix(name, filepath.Ext(name)))
		if err != nil {
			continue
		}
		p := pairs[num]
		if p == nil {
			p = &pair{}
			pairs[num] = p
		}
		full := filepath.Join(base, name)
		if ext == ".in" {
			p.in = full
		} else {
			if p.out == "" {
				p.out = full
			}
		}
	}

	cases := make([]Case, 0, len(pairs))
	for num, p := range pairs {
		if p.in == "" || p.out == "" {
			continue
		}
		cases = append(cases, Case{Num: num, InputPath: p.in, OutputPath: p.out, GroupNum: 1})
	}
	sort.Slice(cases, func(i, j int) bool { return cases[i].Num < cases[j].Num })
	if len(cases) == 0 {
		return nil, fmt.Errorf("目录 %s 下没有测试点", base)
	}
	return cases, nil
}
