# hoj-judge-go

BROJ 判题机的 Go 重构实现。P0（普通判题）与 P1（SPJ / 交互题 / 文件 IO / 子任务计分）
已完成，并与 Java 版 `JudgeServer` 逐字段对拍通过。

设计文档：

- [`../docs/判题机Go重构-P0设计.md`](../docs/判题机Go重构-P0设计.md)
- [`../docs/判题机Go重构-P1设计.md`](../docs/判题机Go重构-P1设计.md)
- [`../docs/判题机Go重构-部署与灰度.md`](../docs/判题机Go重构-部署与灰度.md)

## 构建

需要 Go 1.23+：

```bash
export GOPROXY=https://goproxy.cn,direct
CGO_ENABLED=0 go build -o judge-go ./cmd/judge-server
```

判题机与 go-judge 沙箱（`Sandbox-amd64`）同容器部署，默认连 `http://localhost:5050`。

## 配置

优先读环境变量，缺失时从 Nacos 的 `hoj-prod.yml` 补齐：

| 变量 | 默认 | 说明 |
|---|---|---|
| `JUDGE_SERVER_NAME` | `hoj-judger-1` | 判题机名，写入 `judge.judger` |
| `JUDGE_SERVER_PORT` | `8088` | HTTP 监听端口 |
| `JUDGE_SERVER_IP` | 自动探测 | Nacos 注册 IP |
| `MAX_TASK_NUM` | 核数+1 | 并发判题数（`-1` 同 Java） |
| `JUDGE_REGISTER_DB` | `true` | `false` 时只注册 Nacos、不写 `judge_server`（灰度第一步） |
| `JUDGE_TOKEN` | 空 | `/judge` 等接口的调用凭证 |
| `DB_HOST` / `DB_PORT` / `DB_NAME` / `DB_USERNAME` / `DB_PASSWORD` | 从 Nacos | MySQL |
| `TESTCASE_DIR` | `/judge/test_case` | 测试数据根目录 |
| `SPJ_DIR` | `/judge/spj` | SPJ 产物目录 |
| `INTERACTIVE_DIR` | `/judge/interactive` | 交互程序产物目录 |
| `SANDBOX_URL` | `http://localhost:5050` | go-judge 地址 |
| `NACOS_URL` | `127.0.0.1:8848` | 配置中心地址 |
| `NACOS_USERNAME` / `NACOS_PASSWORD` | 可选 | 配置中心鉴权（按部署配置） |

## 端点

与 Java 版一致：`/version`、`/judge`、`/test-judge`、`/compile-spj`、`/compile-interactive`，
均已实现；另有 `/get-sys-config` 供 backend Dashboard 读取判题机 CPU/内存负载。

## 对拍脚本

`scripts/` 下的脚本需要 ubt 上的测试环境：Java 判题机 8088、Go 判题机 18088、
可访问 `hoj-mysql` / `hoj-judgeserver` 容器。脚本会临时插入 `judge` 行（部分脚本还会
临时建题）并在结束后清理；数据库口令从 `hoj-backend` 容器环境读取，不落盘。

```bash
python3 scripts/difftest.py             # 普通判题 15 组
python3 scripts/difftest_spj.py         # 3 道 SPJ 题 9 组
python3 scripts/difftest_interactive.py # 临时交互题 7 组 + 自动补编译
python3 scripts/difftest_fileio.py      # 临时文件 IO 题 7 组
python3 scripts/difftest_subtask.py     # 3 种子任务模式 9 组
python3 scripts/difftest_testjudge.py   # 在线自测 12 组
python3 scripts/difftest_languages.py   # 20 种语言矩阵 62 组
python3 scripts/difftest_status.py      # OLE / 过程状态 / 取消保护
```

## 与 Java 版的已知差异

- 未知 SPJ/交互语言返回 `CommonResult{status:500}`，Java 返回默认 500 JSON
- 修正了 Java 交互题版本失配时误用 `compileSpj` 的 bug
