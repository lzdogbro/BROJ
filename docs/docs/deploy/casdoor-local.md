# Casdoor 本地联调

## 备份与恢复（重要）

Casdoor 的运行数据不在 `hoj` 库里：它的数据库是容器内 `/logs/casdoor.db`（SQLite），
bind mount 到宿主机 `dogCasdoor/data`，媒体文件在 `dogCasdoor/media`。

**恢复 OJ 备份时，必须把这两个目录一起备份/恢复**，否则会出现「OJ 账号还在、中心身份却对不上」的错位。

### issuer 不一致导致的「账号尚未完成迁移」

`casdoor_identity` 以 `(issuer, subject)` 为键。换机器、换域名、或把生产备份恢复到测试机后，
issuer 会与当前配置不一致，所有账号都会提示「账号尚未完成迁移，请联系管理员」。

系统已内置**自愈**：查询映射时若按当前 issuer 查不到，会跨 issuer 兜底并把旧 issuer 就地改成当前值，
用户下次登录即恢复，无需人工干预。

需要立即批量修复时（一次性、幂等）：

```sql
-- 把 issuer 换成当前 Casdoor 实际地址（从 Nacos 的 hoj-casdoor.yml 读取）
UPDATE casdoor_identity SET issuer = 'https://<当前 issuer>' WHERE issuer <> 'https://<当前 issuer>';
```


## 部署模式

Casdoor 与 OJ 独立部署。OJ 的 Compose 不创建或管理 Casdoor 容器，只通过 OAuth/OIDC
访问向导中配置的外部认证中心。

无参数执行 `./deploy.sh` 时可选择：

- **OJ 原生登录**：`CASDOOR_ENABLED=false`，保留原注册、登录和密码管理流程；
- **Casdoor 统一登录**：向导要求填写服务端地址、Issuer、Client ID/Secret、组织、应用和回调地址。

选择结果写入当前部署目录的 `.env`，并发布为 Nacos 的 `hoj-casdoor.yml`。因此已有部署目录
也可以通过重新运行向导切换，无需把 Casdoor 加进 OJ Docker 网络。认证密钥不会打印到日志。
切换认证模式会使另一种来源签发的 OJ JWT 失效，现有用户需要重新登录。

生产环境的 Issuer、OJ 回调和 dogti 回调应使用 HTTPS，并在 Casdoor 应用中登记完全一致的地址。
切换到统一登录前应先完成旧账号身份映射，或明确启用“首次登录自动创建 OJ 账号”。

向导在选择“Casdoor 统一登录”并填完登录 API 后，会询问是否把现有 OJ 账号同步到
Casdoor（身份映射，默认 Y）；确认后 `do_full_deploy` 在容器启动完成后自动运行
`../dogCasdoor/scripts/migrate.py --apply`，幂等可续跑，避免老账号登录时提示
“账号尚未完成迁移，请联系管理员”。

⚠ 自动迁移有两条硬限制，命中时只会打 warn、不阻断部署，需要人工补跑：

1. 迁移端点必须能从宿主机直连：脚本取的是 **Issuer**，且 `migrate.py` 只接受
   `localhost` / `127.0.0.1`。Issuer 写成局域网 IP 或域名时该步骤必然跳过
   （当前部署就是这种情况）。
2. `conf.txt` 快车道会强制 `AUTO_PROVISION=false` 且 `MIGRATE_USERS=no`，
   因为它不进入交互问答。要迁移就得删掉 `conf.txt` 走手工分支，或直接执行迁移脚本。

当前状态：149 个账号全部已有身份映射（`casdoor_identity` 149 行），均处于启用状态。

- OJ 入口：https://<OJ 地址>:8444
- Casdoor：https://<Casdoor 地址>:8443（控制台同址）
- 后端：6688，前端 `/api` 仍代理到该端口。
- OAuth 回调：https://<OJ 地址>:8444/auth/callback

本地配置位于 `../dogCasdoor`；凭据在 `credentials.json`，不要提交或打印。
实际运行配置写入 Nacos 的独立 `hoj-casdoor.yml` 中 `hoj.casdoor` 节点。
`StartupRunner` 会重写 `hoj-test.yml`，不能把认证配置只放在该文件中。
不要将 `backend.env` 的 `KEY=value` 格式直接粘贴进 YAML；该文件仅适用于环境变量加载。
Docker 后端的 localhost 指向自身，因此认证请求通过共享 Docker 网络访问
`http://dog-casdoor-casdoor-1:8000`，显式开启 `allow-insecure-endpoint`。
浏览器侧签发者地址是 `https://<Casdoor 地址>:8443`。

## 登录测试

1. 打开 OJ，点击登录，使用原来的用户名、密码表单。
2. 输入 **原 OJ 用户名**（包括中文）和原密码，页面不跳转。
3. 登录后确认头像、个人资料和提交记录。
4. OJ 管理员使用同一登录流程，管理权限仍取自 OJ 的 user_role。

Casdoor 的 `built-in/admin` 用于管理认证中心，不自动获得 OJ 身份或管理权限。
中文旧用户名被迁移为稳定的 ASCII 登录名，原名保存在 Casdoor 用户的
`properties.brojUsername`，对应 OJ UID 存在 `properties.brojUid`。
可在 Casdoor 管理界面查找；OJ 登录时会通过不可变 subject 查回中央登录名，
所以用户不需要知道生成的 ASCII 名称。原用户名、UID 和业务记录不变。

OJ 后端只临时接收登录密码，通过 Casdoor 登录 API 获取授权码，再用 PKCE 交换并验证身份，
不会使用 OJ 的旧密码哈希作为回退。错误密码和未满足的 MFA/验证码要求均拒绝登录。
要求额外验证的账号需到认证中心完成；当前弹窗尚未内嵌这些额外验证步骤。
该无跳转方式不会建立浏览器的 Casdoor 跨站会话；需要浏览器 SSO 时仍可使用保留的跳转登录 API。

注册、找回密码（邮箱/手机号验证码）、绑定找回邮箱/手机号**都已由 OJ 后端代理**，
浏览器全程不离开 OJ，普通用户看不到 Casdoor 页面：

| 功能 | 接口 | 说明 |
|---|---|---|
| 注册 | `POST /api/auth/casdoor/register` | 先做本地校验与重名预检，再调 Casdoor `signup`，成功后直接登录并开通 OJ 账号 |
| 找回密码 | `POST /api/auth/casdoor/forgot/request`、`/forgot/confirm` | OJ 发码校验，通过后用应用凭据把新密码写回 Casdoor |
| 绑定邮箱/手机号 | `POST /api/auth/casdoor/email/*`、`/phone/*` | 只写 OJ 的 `user_info`，作为找回凭据 |

注册开关有两处口径必须一致：OJ 的 `webConfig.register`（管理端「网站设置」）与本应用在
Casdoor 的 `enableSignUp`。OJ 侧已做服务端硬门禁，但认证中心页面仍可被直接访问，
关闭注册时务必同步关闭 Casdoor 的 `enableSignUp`。

`/api/auth/casdoor/config` 会返回 `enabled`、`registerEnabled`、`emailReady`、`smsReady`，
前端据此隐藏入口；短信通道未配置时 `smsReady=false`，手机找回不可用。

## 排障

### 登录报「统一认证中心暂时不可用，请稍后重试」

后端按容器名 `dog-casdoor-casdoor-1:8000` 访问认证中心，所以 Casdoor 容器必须挂在 OJ 的
`standalone_hoj-network` 上。**Casdoor 重建后不会自动回到该网络**：2026-12-02 因改
`GOGC/GOMEMLIMIT` 重建，容器掉出 OJ 网络，全站登录立刻变成这句报错（Casdoor 自身
`/api/health` 仍是 200，所以容易误判成认证中心故障）。

已在 `../dogCasdoor/compose.yaml` 里把该网络声明为 external，并固定一个空闲 IP
（hoj 网段已被 Redis/MySQL/Nacos/后端/前端/判题机/mysql-checker 占满）：

```bash
docker exec hoj-backend getent hosts dog-casdoor-casdoor-1          # 应解析出上一步固定的 IP
docker exec hoj-backend curl -s -o /dev/null -w "%{http_code}\n" \
  http://dog-casdoor-casdoor-1:8000/api/health                      # 应返回 200
docker network inspect standalone_hoj-network -f '{{range .Containers}}{{.Name}} {{end}}'
```

手工补网（仅在 compose 声明失效时；用 `--ip` 指定空闲地址）：

```bash
docker network connect --ip <固定 IP> standalone_hoj-network dog-casdoor-casdoor-1
```

### 登录报「用户名或密码错误」

Casdoor 的原始失败原因现在会透传到前端：连错时显示「再错 N 次将临时锁定 15 分钟」，
锁定期显示「已临时锁定，请 15 分钟后再试」，不再是笼统的一句话。阈值取应用 `broj` 的
`failed_signin_limit=5` / `failed_signin_frozen_time=15`（分钟）。

需要立即解锁时（**会写 SQLite，先备份** `../dogCasdoor/data/casdoor.db`）：

```bash
docker exec -u 0 dog-casdoor-casdoor-1 chmod 666 /logs/casdoor.db
sqlite3 ../dogCasdoor/data/casdoor.db \
  "update user set signin_wrong_times=0, last_signin_wrong_time='' where name='<casdoor 用户名>';"
docker exec -u 0 dog-casdoor-casdoor-1 chmod 640 /logs/casdoor.db
```

`chmod` 是为了让宿主机的 `sqlite3` 能写容器内文件；务必改回 640，否则 Casdoor 自身的
权限假定被打破。查被尝试的账号可看 `record` 表：
`select created_time, client_ip, json_extract(object,'$.username'), response from record where action='login' order by created_time desc limit 10;`

## 自动验证

在仓库根目录执行：

```bash
python3 ../dogCasdoor/scripts/smoke_local.py
```

脚本只连接本地 Docker 和本地 HTTP 服务，创建随机临时账号，验证真实 MD5 密码登录、
PKCE 授权码交换、原 UID 保留、登录后接口、重复回调拒绝、管理员权限隔离、
旧用户名无跳转登录、错误密码拒绝和退出登录。脚本刻意将临时账号的 OJ 密码哈希设为不可用，
验证密码确实由认证中心校验。随后删除本次创建的临时账号及其 OJ 记录。
不修改现有用户密码。

## 更新后端

```bash
cd hoj-springboot
JAVA_HOME=/home/dog/jdk25 mvn clean package -DskipTests
docker cp DataBackup/target/hoj-backend-4.6.jar hoj-backend:/app.jar
docker restart hoj-backend
```

`hoj-springboot/pom.xml` 是 `<release>25</release>`，而 ubt 宿主默认只有 JDK 8/21，
直接 `mvn` 会编译失败（且必须在 `hoj-springboot` 聚合器里构建，单模块会取到 `~/.m2`
里的旧 `hoj-api`）。JDK 25 从后端容器里取即可（一次性）：

```bash
docker cp hoj-backend:/opt/java/openjdk /home/dog/jdk25   # Temurin 25，约 253MB
```

替换前后都保留旧 JAR 便于回滚：`docker cp hoj-backend:/app.jar /home/dog/backup/app.jar.bak-$(date +%Y%m%d-%H%M%S)`。

热替换只改容器可写层，`docker compose up --build` 重建容器会回到镜像里的旧 JAR；
需要长期生效就把 JAR 放进 `myhoj-deploy/src/backend/` 再重建镜像。

`../dogCasdoor/scripts/activate_local.py` **只适用于旧的本地联调环境**：它硬要求
`--frontend` 为 `http://localhost:8066` 或 `http://localhost:8068`，会把 issuer 改写为
`credentials.json` 里的 endpoint、把 `auto-provision` 强制设为 true，并覆盖 Nacos 的
`hoj-casdoor.yml`。当前 HTTPS 部署直接用它会把认证配置改坏。

## 撤销与封禁

- OJ 封禁（`user_info.status`）由自身权限链即时生效。
- 认证中心的封禁/删除由 `CasdoorStatusGuard` 在 Shiro 鉴权链上复核：以 60 秒 TTL 缓存
  “可用”、300 秒缓存“已封禁”、5 秒缓存“中心不可用”。因此中心封禁最迟约 60 秒内
  让已签发的 OJ JWT 失效；中心不可用时 fail-open，不会导致全站 401。
- 没有身份映射的账号跳过该复核，行为与改造前一致。
- **OJ 退出只撤销 OJ 登录态**，不会结束浏览器里的 Casdoor 会话；需要浏览器 SSO 退出
  时得另外跳转认证中心的退出地址。
- Casdoor 侧单独删除或禁用用户不会清理 OJ 的 `user_info`，只会被上述复核拦下；
  反之在 OJ 删除用户会清掉身份映射，但**不会**删除 Casdoor 账号（该账号仍可登录
  Casdoor 与 dogti，需要时请在 Casdoor 控制台处理）。
