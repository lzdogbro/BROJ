# 鲸小有题（dogti）

非编程题答题系统。Vue 3/Vite 前端在本目录，后端复用 BROJ Spring Boot 的认证和数据库连接，业务表使用 `ti_` 前缀，不使用 OJ 编程题、提交或判题机。

## 运行

```bash
# 仓库根目录：增量建表，不清库
./deploy.sh migrate
# 从聚合器构建后端；需将新 jar 同步到本地服务再重启
./deploy.sh build
docker cp hoj-springboot/DataBackup/target/hoj-backend-4.6.jar hoj-backend:/app.jar
docker restart hoj-backend
# 启动新站
cd dogti
npm ci
npm run dev
```

访问 http://localhost:8070 。`/api` 代理到 localhost:6688。`npm run build` 生成独立 `dist/`。

生产环境使用本目录 `nginx.conf` 示例部署 dist，配置 `/api` 反向代理及 history 路由。现有 deploy.sh 会应用 Dogti 表结构；Dogti 前端独立构建发布，避免覆盖 OJ 前端。

## 身份与权限

复用 `/api/login`、Casdoor、HOJ JWT 和退出登录接口。不另存账号密码。Dogti 使用自己 origin 下的 `dogti.token`，不同端口或域名的 localStorage 不共享；统一认证中心已有会话时可再次授权登录。

- USER：答题、成绩、错题。
- TEACHER：管理自己的题目、题单、练习，批改对应答卷。不能给自己评分。
- ADMIN：全部业务数据、创建考试、管理普通用户和教师。
- SUPER_ADMIN：全部权限、分配管理员/超级管理员、品牌设置。

已有 OJ `root` 作为首位超级管理员；其他 OJ 角色不自动映射为 Dogti 管理员，由超级管理员在用户管理中授权。角色表 `ti_role` 每次请求实时读取，停用仅影响本应用；共享账号被封禁仍会拒绝访问。普通管理员不能操作同级或更高角色，不能修改自己权限。OJ root 不能通过本应用降权或停用。

Casdoor 开启时，配置 `CASDOOR_DOGTI_REDIRECT_URI`，默认 `http://localhost:8070/auth/callback`，并在同一 Casdoor application 的 redirect URLs 白名单中登记。`/api/auth/casdoor/dogti/start` 使用服务器固定回调，state 在 Redis 中绑定浏览器 cookie、PKCE 与回调地址。生产域名须使用 HTTPS。

## 业务规则

- 单选、多选、判断自动判分；多选须完全匹配，无部分分。
- 填空、简答始终人工评分，可填写参考答案、解析与评语。分数允许两位小数。
- 未交卷接口剔除参考答案和解析；答案由服务端判定。答卷保存题目和分值快照，后续改题不影响旧卷。
- 公开题单允许重复练习；练习/考试仅指定用户名可参加。
- 考试设置起止时间与时长，一人一卷；开始、保存、提交都校验服务端时间。每 30 秒扫描到期答卷，离线也会按最近已保存答案交卷。
- 浏览器每 10 秒自动保存、交卷前保存、离开答题页前保存；关闭页面提示未交卷。
- 已产生答卷的题单不允许修改，需新建副本；删除为软删除，历史答卷保留。
- 错题本按最近一次已批改结果整理，待批改答案不覆盖已知结果。
- 当前列表有上限：题单、答卷及错题计算读取最近 200 条；题库每页 20 条，选人最多 100 个，试卷最多 100 题。

## API

统一前缀 `/api/ti`，返回 `CommonResult`，前端同时处理 HTTP 状态和 body.status。

- `GET /settings`：公开品牌；`PUT /settings`：超级管理员更新。
- `GET /me`：实时用户角色。
- `GET/POST /questions`、`GET/PUT/DELETE /questions/{id}`：题目。
- `GET/POST /sets`、`GET/PUT/DELETE /sets/{id}`：题单与任务。
- `POST /attempts`：开始；`GET /attempts`：答卷列表；`GET /attempts/{id}`：答卷。
- `PUT /attempts/{id}/answers`：保存；`POST /attempts/{id}/submit`：交卷。
- `POST /attempts/{id}/review`：主观题评分。
- `GET /mistakes`：错题；`GET /users`、`PUT /users/{uid}`：用户与角色。

管理查询使用 `manage=true`，阅卷列表 `review=true`；后端独立校验角色及创建者，不信任前端参数。

## 验证

```bash
npm run build
# 仓库根目录（默认 Maven 跳过测试，必须显式关闭）
mvn -f hoj-springboot/pom.xml -pl DataBackup -am -DskipTests=false \
  -Dtest=TiGradingTest -Dsurefire.failIfNoSpecifiedTests=false test
```

`TiIntegrationTest` 使用独立 `dogti_test` 数据库：设置 `DOGTI_INTEGRATION=true` 和 `DOGTI_TEST_MYSQL_PORT` 才运行。测试会清理该独立库的测试表，禁止指向业务库。覆盖双次幂等迁移、答案保护、题目快照、人工评分、角色越权、定时考试和重复交卷。
