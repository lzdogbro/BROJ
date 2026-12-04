package api

import (
	"encoding/json"
	"net/http"

	"github.com/broj/judge-go/internal/config"
	"github.com/broj/judge-go/internal/dto"
	"github.com/broj/judge-go/internal/judge"
)

type handler struct {
	cfg *config.Config
	p   *judge.Pipeline
}

// NewRouter 注册与 Java 版一致的 6 个端点。
func NewRouter(cfg *config.Config, p *judge.Pipeline) http.Handler {
	h := &handler{cfg: cfg, p: p}
	mux := http.NewServeMux()
	mux.HandleFunc("/version", h.version)
	mux.HandleFunc("/get-sys-config", h.sysConfig)
	mux.HandleFunc("/judge", h.judge)
	mux.HandleFunc("/test-judge", h.testJudge)
	mux.HandleFunc("/compile-spj", h.compileSpj)
	mux.HandleFunc("/compile-interactive", h.compileInteractive)
	return mux
}

func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json;charset=UTF-8")
	_ = json.NewEncoder(w).Encode(v)
}

func (h *handler) version(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, dto.Success(h.p.Version(), "运行正常"))
}

func (h *handler) judge(w http.ResponseWriter, r *http.Request) {
	var body dto.ToJudgeDTO
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
		writeJSON(w, dto.Error[any](400, "调用参数错误！"))
		return
	}
	if body.Token == "" || body.Token != h.cfg.JudgeToken {
		writeJSON(w, dto.Error[any](403, "对不起！您使用的判题服务调用凭证不正确！访问受限！"))
		return
	}
	if body.Judge == nil || body.Judge.SubmitID == nil || body.Judge.Pid == nil {
		writeJSON(w, dto.Error[any](400, "调用参数错误！请检查您的调用参数！"))
		return
	}
	if err := h.p.Judge(r.Context(), &body); err != nil {
		writeJSON(w, dto.Error[any](500, err.Error()))
		return
	}
	writeJSON(w, dto.Success[any](nil, "判题机评测完成！"))
}

func (h *handler) testJudge(w http.ResponseWriter, r *http.Request) {
	var body dto.TestJudgeReq
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
		writeJSON(w, dto.Error[any](400, "调用参数错误！"))
		return
	}
	if body.Token != h.cfg.JudgeToken {
		writeJSON(w, dto.Error[any](403, "对不起！您使用的判题服务调用凭证不正确！访问受限！"))
		return
	}
	if body.Code == "" || body.Language == "" || body.UniqueKey == "" ||
		body.TimeLimit == nil || body.MemoryLimit == nil || body.StackLimit == nil {
		writeJSON(w, dto.Error[any](400, "调用参数错误！请检查您的调用参数！"))
		return
	}
	res, err := h.p.TestJudge(r.Context(), &body)
	if err != nil {
		writeJSON(w, dto.Error[any](500, err.Error()))
		return
	}
	writeJSON(w, dto.Success(res, ""))
}

func (h *handler) compileSpj(w http.ResponseWriter, r *http.Request) {
	h.compileLike(w, r, false)
}

func (h *handler) compileInteractive(w http.ResponseWriter, r *http.Request) {
	h.compileLike(w, r, true)
}

func (h *handler) compileLike(w http.ResponseWriter, r *http.Request, interactive bool) {
	var body dto.CompileDTO
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
		writeJSON(w, dto.Error[any](400, "调用参数错误！"))
		return
	}
	if body.Token != h.cfg.JudgeToken {
		writeJSON(w, dto.Error[any](403, "对不起！您使用的判题服务调用凭证不正确！访问受限！"))
		return
	}
	var err error
	if interactive {
		err = h.p.CompileInteractive(r.Context(), &body)
	} else {
		err = h.p.CompileSPJ(r.Context(), &body)
	}
	if err != nil {
		writeJSON(w, dto.Error[any](500, err.Error()))
		return
	}
	writeJSON(w, dto.Success[any](nil, "编译成功！"))
}
