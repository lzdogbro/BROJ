package language

import (
	_ "embed"
	"fmt"
	"io"
	"strconv"
	"strings"
	"time"

	"gopkg.in/yaml.v3"
)

//go:embed language.yml
var raw []byte

// Spec 与 Java 版 LanguageConfig 对齐。
type Spec struct {
	Language  string `yaml:"language"`
	SrcPath   string `yaml:"src_path"`
	ExePath   string `yaml:"exe_path"`
	Compile   Stage  `yaml:"compile"`
	Run       Stage  `yaml:"run"`
}

type Stage struct {
	Env         string `yaml:"env"`
	Command     string `yaml:"command"`
	MaxCPUTime  string `yaml:"maxCpuTime"`
	MaxRealTime string `yaml:"maxRealTime"`
	MaxMemory   string `yaml:"maxMemory"`
}

func (s *Stage) CPUTime() time.Duration { return duration(s.MaxCPUTime, 5*time.Second) }
func (s *Stage) RealTime() time.Duration { return duration(s.MaxRealTime, 10*time.Second) }
func (s *Stage) MemoryBytes() int64      { return sizeBytes(s.MaxMemory, 256<<20) }

var specs map[string]*Spec

func init() {
	specs = map[string]*Spec{}
	dec := yaml.NewDecoder(strings.NewReader(string(raw)))
	for {
		var s Spec
		if err := dec.Decode(&s); err != nil {
			if err == io.EOF {
				break
			}
			panic("解析 language.yml 失败: " + err.Error())
		}
		if s.Language == "" {
			continue
		}
		specs[s.Language] = &s
	}
}

// Get 按语言名取配置（与 DB language 表的 name 一致）。
func Get(name string) (*Spec, error) {
	s, ok := specs[name]
	if !ok {
		return nil, fmt.Errorf("不支持的语言: %s", name)
	}
	return s, nil
}

// ALL 返回全部已配置语言名。
func ALL() []string {
	out := make([]string, 0, len(specs))
	for k := range specs {
		out = append(out, k)
	}
	return out
}

// Expand 把 {src_path} / {exe_path} 替换为实际路径，再按 shell 规则切分为 argv。
// 注意：不能简单用 Fields —— Java 的编译命令形如 /bin/bash -c "javac ... && jar ..."，
// 引号内的整段必须作为一个参数。
func (s *Spec) Expand(cmd, srcPath, exePath string) []string {
	cmd = strings.ReplaceAll(cmd, "{src_path}", srcPath)
	cmd = strings.ReplaceAll(cmd, "{exe_path}", exePath)
	return splitCommand(cmd)
}

// splitCommand 模拟 JudgeUtils.translateCommandline：支持单/双引号与反斜杠转义。
func splitCommand(s string) []string {
	var out []string
	var buf strings.Builder
	var inSingle, inDouble, has bool
	for i := 0; i < len(s); i++ {
		c := s[i]
		switch {
		case inSingle:
			if c == '\'' {
				inSingle = false
			} else {
				buf.WriteByte(c)
			}
		case inDouble:
			if c == '"' {
				inDouble = false
			} else if c == '\\' && i+1 < len(s) {
				i++
				buf.WriteByte(s[i])
			} else {
				buf.WriteByte(c)
			}
		default:
			switch c {
			case ' ', '\t':
				if has {
					out = append(out, buf.String())
					buf.Reset()
					has = false
				}
			case '\'':
				inSingle, has = true, true
			case '"':
				inDouble, has = true, true
			case '\\':
				if i+1 < len(s) {
					i++
					buf.WriteByte(s[i])
					has = true
				}
			default:
				buf.WriteByte(c)
				has = true
			}
		}
	}
	if has {
		out = append(out, buf.String())
	}
	return out
}

var defaultEnv = []string{
	"PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
	"LANG=en_US.UTF-8", "LC_ALL=en_US.UTF-8", "LANGUAGE=en_US:en", "HOME=/w",
}

var python3Env = []string{"LANG=en_US.UTF-8", "LANGUAGE=en_US:en", "LC_ALL=en_US.UTF-8", "PYTHONIOENCODING=utf-8"}

var golangCompileEnv = []string{"GOCACHE=/w", "GOPATH=/w/go",
	"PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
	"LANG=en_US.UTF-8", "LANGUAGE=en_US:en", "LC_ALL=en_US.UTF-8"}

var golangRunEnv = []string{"GOCACHE=off", "GODEBUG=madvdontneed=1",
	"PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
	"LANG=en_US.UTF-8", "LANGUAGE=en_US:en", "LC_ALL=en_US.UTF-8"}

// Envs 把 language.yml 里的 env 名字解析为环境变量列表。
func Envs(name string) []string {
	switch name {
	case "python3":
		return python3Env
	case "golang_compile":
		return golangCompileEnv
	case "golang_run":
		return golangRunEnv
	default:
		return defaultEnv
	}
}

func duration(s string, def time.Duration) time.Duration {
	if s == "" {
		return def
	}
	if d, err := time.ParseDuration(s); err == nil {
		return d
	}
	return def
}

func sizeBytes(s string, def int64) int64 {
	if s == "" {
		return def
	}
	s = strings.ToLower(strings.TrimSpace(s))
	mult := int64(1)
	switch {
	case strings.HasSuffix(s, "mb"):
		mult, s = 1<<20, strings.TrimSuffix(s, "mb")
	case strings.HasSuffix(s, "m"):
		mult, s = 1<<20, strings.TrimSuffix(s, "m")
	case strings.HasSuffix(s, "kb"):
		mult, s = 1<<10, strings.TrimSuffix(s, "kb")
	case strings.HasSuffix(s, "gb"):
		mult, s = 1<<30, strings.TrimSuffix(s, "gb")
	}
	n, err := strconv.ParseFloat(strings.TrimSpace(s), 64)
	if err != nil {
		return def
	}
	return int64(n * float64(mult))
}
