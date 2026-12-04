package judge

import (
	"crypto/md5"
	"encoding/hex"
	"os"
	"regexp"
	"strings"
)

var wsPattern = regexp.MustCompile(`[ \t\n\x0B\f\r]+`)

// Expected 单个测试点期望输出的三种 md5（与 Java 版 ProblemTestCaseUtils 的语义一致）。
type Expected struct {
	OutputMD5      string
	EOFStrippedMD5 string
	AllStrippedMD5 string
}

func md5hex(s string) string {
	sum := md5.Sum([]byte(s))
	return hex.EncodeToString(sum[:])
}

// LoadExpected 读取 .out 文件并计算三种摘要。
func LoadExpected(path string) (Expected, error) {
	b, err := os.ReadFile(path)
	if err != nil {
		return Expected{}, err
	}
	content := string(b)
	return Expected{
		OutputMD5:      md5hex(content),
		EOFStrippedMD5: md5hex(rtrim(content)),
		AllStrippedMD5: md5hex(wsPattern.ReplaceAllString(content, "")),
	}, nil
}

// rtrim 等价于 Java 的 StrUtil.trimEnd + EOL_PATTERN 清理。
func rtrim(s string) string {
	s = strings.TrimRightFunc(s, func(r rune) bool {
		switch r {
		case ' ', '\t', '\n', '\r', '\v', '\f':
			return true
		}
		return false
	})
	return strings.TrimRight(s, "\r\n")
}

// CompareOutput 与 Java 版 DefaultJudge.compareOutput 一致：
// 1) 去掉行尾空白后比 md5；2) 不比空白后比 md5；3) 全去空白后比 md5 判 PE；否则 WA。
func CompareOutput(userOutput string, removeEOLBlank bool, exp Expected) int {
	if removeEOLBlank {
		if md5hex(rtrim(userOutput)) == exp.EOFStrippedMD5 {
			return StatusAC
		}
	} else {
		if md5hex(userOutput) == exp.OutputMD5 {
			return StatusAC
		}
	}
	if md5hex(wsPattern.ReplaceAllString(userOutput, "")) == exp.AllStrippedMD5 {
		return StatusPE
	}
	return StatusWA
}
