package main

import (
	"context"
	"errors"
	"log"
	"net/http"
	"os"
	"os/signal"
	"runtime"
	"syscall"
	"time"

	"github.com/broj/judge-go/internal/api"
	"github.com/broj/judge-go/internal/config"
	"github.com/broj/judge-go/internal/judge"
	"github.com/broj/judge-go/internal/sandbox"
	"github.com/broj/judge-go/internal/store"
)

func main() {
	log.SetFlags(log.LstdFlags | log.Lshortfile)

	cfg, err := config.Load()
	if err != nil {
		log.Fatalf("加载配置失败: %v", err)
	}
	log.Printf("[Init] 判题机 %s，监听 :%d，并发上限 %d", cfg.ServerName, cfg.Port, cfg.MaxTaskNum)

	db, err := store.Open(cfg)
	if err != nil {
		log.Fatalf("连接数据库失败: %v", err)
	}
	defer db.Close()

	// 对齐 Java StartupRunner：先登记 judge_server，否则 backend 的 ChooseUtils 选不到本实例。
	// 灰度期可设 JUDGE_REGISTER_DB=false：只注册 Nacos、不写库，backend 不会派单。
	if cfg.RegisterDB {
		if err := store.RegisterJudgeServer(context.Background(), db, cfg.ServerName,
			cfg.ServerAddress(), cfg.Port, cfg.MaxTaskNum, runtime.NumCPU()); err != nil {
			log.Printf("[Warn] 写入 judge_server 失败: %v", err)
		}
	}

	sb := sandbox.New(cfg.SandboxURL)
	pipeline := judge.NewPipeline(cfg, db, sb, cfg.MaxTaskNum)

	srv := &http.Server{
		Addr:              ":" + itoa(cfg.Port),
		Handler:           api.NewRouter(cfg, pipeline),
		ReadHeaderTimeout: 10 * time.Second,
	}

	go func() {
		log.Printf("[Init] HTTP 服务已启动")
		if err := srv.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			log.Fatalf("HTTP 服务异常: %v", err)
		}
	}()

	// Nacos 注册（失败不阻断判题，仅告警）
	if err := config.RegisterToNacos(cfg); err != nil {
		log.Printf("[Warn] Nacos 注册失败: %v", err)
	} else {
		log.Printf("[Init] Nacos 注册成功: %s:%d", cfg.ServerAddress(), cfg.Port)
	}

	quit := make(chan os.Signal, 1)
	signal.Notify(quit, syscall.SIGINT, syscall.SIGTERM)
	<-quit
	log.Printf("[Exit] 收到退出信号，开始关闭")

	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	if err := srv.Shutdown(ctx); err != nil {
		log.Printf("[Exit] 关闭异常: %v", err)
	}
	log.Printf("[Exit] 已退出")
}

func itoa(i int) string {
	if i == 0 {
		return "0"
	}
	var b [8]byte
	p := len(b)
	for i > 0 {
		p--
		b[p] = byte('0' + i%10)
		i /= 10
	}
	return string(b[p:])
}
