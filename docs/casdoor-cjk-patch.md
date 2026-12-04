# Casdoor 中文用户名补丁（自维护镜像）

## 现状

| 项 | 值 |
|---|---|
| 生产镜像 | `buruo-casdoor:v4.20.0-cjk`（ali-dog 本地镜像，**不推 registry**） |
| 基线 | `casbin/casdoor@sha256:afaafe1c58a3...`（v4.20.0，2026-10-11 构建） |
| compose | `/www/wwwroot/casdoor/compose.yaml`（改动前备份为 `compose.yaml.bak-*`） |
| 补丁位置 | `util/validation.go` 第 41/42 行 |

## 为什么改

Casdoor 原版禁止非 ASCII 用户名，导致中文名只能绕开 API 直接写 `casdoor.user` 表。改成 Unicode 正则后，注册、管理接口建号、改名全部原生支持中文。

补丁脚本：`patch-casdoor-cjk.py`（放在本目录，可重复使用）。

## 构建步骤

### 1. 准备源码

```bash
# 版本与线上基线对齐（当前 v4.20.0）
curl -sL https://codeload.github.com/casdoor/casdoor/tar.gz/refs/tags/v4.20.0 -o casdoor.tgz
tar xzf casdoor.tgz
python3 patch-casdoor-cjk.py casdoor-4.20.0
```

### 2. ubt 编译（不要用 ali-dog，避免影响生产）

```bash
cd ~/build/casdoor-cjk
cat > Dockerfile.build <<'EOF'
FROM golang:1.25 AS build
WORKDIR /go/src/casdoor
ENV GOPROXY=https://goproxy.cn,direct
ENV GOTOOLCHAIN=local
COPY go.mod go.sum ./
RUN go mod download
COPY . .
RUN CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -ldflags="-w -s" -o server_linux_amd64 .
EOF
docker build -f Dockerfile.build --target build -t casdoor-cjk-build .
docker create --name casdoor-bin casdoor-cjk-build
docker cp casdoor-bin:/go/src/casdoor/server_linux_amd64 ./server_linux_amd64
docker rm casdoor-bin
```

补丁只改了后端，**前端直接用官方镜像里的**，不需要 yarn build。

### 3. ali-dog 打镜像

```bash
# 传二进制（必须 chmod +x，否则容器起不来：exec /server: permission denied）
scp server_linux_amd64 root@116.62.77.102:/tmp/casdoor-cjk-img/
ssh root@116.62.77.102 'cd /tmp/casdoor-cjk-img && chmod 755 server_linux_amd64'
# Dockerfile
cat > Dockerfile <<'EOF'
FROM casbin/casdoor:latest
COPY --chown=1000:1000 server_linux_amd64 /server
EOF
docker build -t buruo-casdoor:v4.20.0-cjk /tmp/casdoor-cjk-img
```

### 4. 换镜像

```bash
cd /www/wwwroot/casdoor
cp -a compose.yaml compose.yaml.bak-$(date +%Y%m%d-%H%M%S)
sed -i 's|image: casbin/casdoor@sha256:<旧digest>|image: buruo-casdoor:v4.20.0-cjk|' compose.yaml
docker compose up -d casdoor
curl -s http://127.0.0.1:8002/api/health
```

## 升级 Casdoor 时

1. 取新版本源码 → 跑一遍 `patch-casdoor-cjk.py`
2. 按上面步骤编译、打镜像（tag 换成新版本号）
3. 换 compose 的 image
4. **必须回归测试**：中文名建号、中文名登录、连续下划线仍被拒
5. OK 后再删旧镜像

## 已验证的行为（生产 + ubt）

| 用例 | 结果 |
|---|---|
| `张三` / `欧阳娜娜` 建号（signup） | ✅ 成功 |
| `测试子` 建号（add-user 管理接口） | ✅ 成功 |
| 中文名登录 | ✅ 成功 |
| `zhang__san`（连续下划线） | ❌ 仍被拒（原规则保留） |
| `_abc`（下划线开头） | ❌ 仍被拒 |
| `张 三`（含空格） | ❌ 仍被拒 |

## 注意

- 这个镜像**不再是官方 digest 锁定**，需要自己管升级；官方新版本不会自动生效。
- Casdoor 升级时曾遇到数据库 schema 变化（`encrypted_data_key` 之类），升级前先备份 `casdoor` 库。
- `user.signup_application` 必须写**应用裸名**（`broj`），写成 `admin/broj` 会让登录报 `the application for user xxx is not found`。
