package sandbox

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"time"
)

// Client 是 go-judge 沙箱的 HTTP 客户端（与 Java 版 SandboxRun 使用同一协议）。
type Client struct {
	base string
	hc   *http.Client
}

func New(base string) *Client {
	return &Client{base: base, hc: &http.Client{Timeout: 180 * time.Second}}
}

// File 沙箱文件描述，按用途使用不同字段。
type File struct {
	Content *string `json:"content,omitempty"`
	Src     string  `json:"src,omitempty"`
	Name    string  `json:"name,omitempty"`
	Max     int64   `json:"max,omitempty"`
	FileID  string  `json:"fileId,omitempty"`
}

// Cmd 单条执行命令。
type Cmd struct {
	Args          []string         `json:"args"`
	Env           []string         `json:"env,omitempty"`
	Files         []*File          `json:"files,omitempty"`
	CPULimit      int64            `json:"cpuLimit,omitempty"`   // ns
	ClockLimit    int64            `json:"clockLimit,omitempty"` // ns
	MemoryLimit   int64            `json:"memoryLimit,omitempty"`
	ProcLimit     int              `json:"procLimit,omitempty"`
	StackLimit    int64            `json:"stackLimit,omitempty"`
	CopyIn        map[string]*File `json:"copyIn,omitempty"`
	CopyOut       []string         `json:"copyOut,omitempty"`
	CopyOutCached []string         `json:"copyOutCached,omitempty"`
	CopyOutDir    string           `json:"copyOutDir,omitempty"`
}

// PipeIndex 管道映射的一端：第 index 条命令的 fd。
type PipeIndex struct {
	Index int `json:"index"`
	FD    int `json:"fd"`
}

// PipeMap 两条命令之间的管道映射。In 为写端，Out 为读端。
type PipeMap struct {
	In    PipeIndex `json:"in"`
	Out   PipeIndex `json:"out"`
	Max   int64     `json:"max,omitempty"`
	Proxy bool      `json:"proxy,omitempty"`
	Name  string    `json:"name,omitempty"`
}

// Request /run 请求体。
type Request struct {
	Cmd         []*Cmd    `json:"cmd"`
	PipeMapping []PipeMap `json:"pipeMapping,omitempty"`
}

// Result /run 返回的单条结果。
type Result struct {
	Status     string            `json:"status"`
	ExitStatus int               `json:"exitStatus"`
	Time       int64             `json:"time"`   // ns
	Memory     int64             `json:"memory"` // byte
	Files      map[string]string `json:"files"`
	FileIDs    map[string]string `json:"fileIds"`
	Error      string            `json:"error"`
}

// Run 调用 /run。
func (c *Client) Run(ctx context.Context, req *Request) ([]Result, error) {
	body, err := json.Marshal(req)
	if err != nil {
		return nil, err
	}
	httpReq, err := http.NewRequestWithContext(ctx, http.MethodPost, c.base+"/run", bytes.NewReader(body))
	if err != nil {
		return nil, err
	}
	httpReq.Header.Set("Content-Type", "application/json")
	resp, err := c.hc.Do(httpReq)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	raw, err := io.ReadAll(io.LimitReader(resp.Body, 64<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode != 200 {
		return nil, fmt.Errorf("沙箱返回 %d: %s", resp.StatusCode, string(raw))
	}
	var out []Result
	if err := json.Unmarshal(raw, &out); err != nil {
		return nil, fmt.Errorf("解析沙箱响应失败: %w, body=%s", err, string(raw))
	}
	return out, nil
}

// DeleteFile 清理 copyOutCached 产生的文件。
func (c *Client) DeleteFile(ctx context.Context, id string) {
	if id == "" {
		return
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodDelete, c.base+"/file/"+id, nil)
	if err != nil {
		return
	}
	if resp, err := c.hc.Do(req); err == nil {
		_ = resp.Body.Close()
	}
}
