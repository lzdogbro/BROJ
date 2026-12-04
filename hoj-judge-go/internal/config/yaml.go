package config

import "strings"

// flattenYAML 把简单嵌套 YAML 拍平成 "a.b.c" -> 值，仅支持本项目配置使用到的格式。
// 忽略注释、列表与多行字符串。
func flattenYAML(src string) map[string]string {
	out := map[string]string{}
	type frame struct {
		indent int
		key    string
	}
	var stack []frame

	for _, raw := range strings.Split(src, "\n") {
		line := strings.TrimRight(raw, "\r")
		trimmed := strings.TrimSpace(line)
		if trimmed == "" || strings.HasPrefix(trimmed, "#") || strings.HasPrefix(trimmed, "-") {
			continue
		}
		indent := len(line) - len(strings.TrimLeft(line, " "))
		idx := strings.Index(trimmed, ":")
		if idx < 0 {
			continue
		}
		key := strings.TrimSpace(trimmed[:idx])
		val := strings.TrimSpace(trimmed[idx+1:])

		for len(stack) > 0 && stack[len(stack)-1].indent >= indent {
			stack = stack[:len(stack)-1]
		}
		path := key
		if len(stack) > 0 {
			path = stack[len(stack)-1].key + "." + key
		}
		if val == "" {
			stack = append(stack, frame{indent: indent, key: path})
			continue
		}
		out[path] = strings.Trim(val, `"'`)
	}
	return out
}
