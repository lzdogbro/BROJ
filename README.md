# 菠萝 OJ（BROJ）

> **BROJ** — 面向编程教学的在线评测系统（Online Judge），基于 [HimitZH/HOJ](https://github.com/HimitZH/HOJ) 二次开发，由 [lzdogbro](https://github.com/lzdogbro) 维护并开源。
>
> **分支说明**：主分支 `master` 为全栈现代化新版（Spring Boot 4 / Java 25 / Vue 3）；旧技术版本（Spring Boot 2.2.6 / Java 8 / Vue 2.6）保留在备份分支 `legacy/boot2-vue2`，仅作历史存档。

![logo](./logo.png)

[![Java](https://img.shields.io/badge/Java-25-informational)](http://openjdk.java.net/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.1-success)](https://spring.io/projects/spring-boot)
[![SpringCloud Alibaba](https://img.shields.io/badge/Spring%20Cloud%20Alibaba-2025.1.0.0-success)](https://spring.io/projects/spring-cloud-alibaba)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-blue)](https://www.mysql.com/)
[![Redis](https://img.shields.io/badge/Redis-7.x-red)](https://redis.io/)
[![Nacos](https://img.shields.io/badge/Nacos-2.4.3-%23267DF7)](https://github.com/alibaba/nacos)
[![Vue](https://img.shields.io/badge/Vue-3.4-success)](https://cn.vuejs.org/)
[![GitHub](https://img.shields.io/github/stars/lzdogbro/BROJ?style=social)](https://github.com/lzdogbro/BROJ)
[![License](https://img.shields.io/badge/License-MIT-blue)](./LICENSE)

简体中文 | [English](./README-EN.md)

## 一、项目简介

BROJ（菠萝 OJ）是一个面向**少儿 / 青少年编程教学**场景的在线评测系统：学生在浏览器里写代码、提交判题、看结果，老师在后台管题目、出作业、看学习进度。

技术上基于 [HOJ](https://github.com/HimitZH/HOJ)（Vue 3 + Spring Boot 4 + Spring Cloud Alibaba），在保留原版全部能力的基础上，针对教学场景做了增强：PK 对战、统一身份认证、新手指引、作业与题单、蓝绿部署等。适合个人教师或小型机构直接部署使用。

### 核心特性

**基础能力（继承自 HOJ）：**

- **多语言评测**：C、C++、C#、Python、PyPy、Go、Java、JavaScript、PHP、Ruby、Rust 等
- **丰富评测模式**：普通测评、特殊测评（SPJ）、交互测评、在线自测、子任务分组、文件 IO
- **比赛系统**：ACM / OI 赛制，支持打星队伍、关注队伍、外榜、滚榜
- **远程评测**：HDU、POJ、Codeforces（含 GYM）、AtCoder、SPOJ、LIBRE
- **训练与团队**：私有 / 公开训练、团队协作
- **讨论区与站内消息**、PC / 移动端适配

**教学增强（BROJ 新增）：**

- **⚡ PK 对战**：实时 1v1 编程对战，Elo 天梯、历史记录回算、邀请与倒计时
- **⚔️ 对战大厅**：`/battle` 在线对手筛选、随机/自选选题
- **🔐 统一认证**：接入 Casdoor，账号可跨项目复用；自维护镜像支持中文用户名建号与改名（见 `docs/新手指引与统一认证.md`）
- **🧭 新手指引**：首次登录 6 步遮罩引导（找题库 → 挑题 → 写代码 → 填用例 → 运行自测 → 提交），不拦截点击
- **🎆 首次 AC 烟花**：题目首次通过时播放彩带烟花并浮出完成文案
- **🔄 账号对账**：每小时比对 Casdoor 与本地账号，认证中心已注销的账号自动清理（删前导出 SQL 备份）
- **🛡️ 蓝绿部署**：双后端实例 + nginx 上游故障转移，升级期间零中断
- **🔑 登录安全**：MD5 → BCrypt 平滑迁移，老账号兼容登录
- **💬 私聊系统**：一对一私信、联系人列表、未读提醒
- **📚 题单系统**：公开 / 私有题单、密码访问、分类管理与搜索
- **📝 论坛系统**：帖子可关联题目，点赞、举报与后台管理
- **🎓 作业功能**：课程作业发布与提交，学生组管理、时间窗约束、AC 制完成判定
- **🏆 统一排名**：题目排名（动态定价 50～500 分）与对战排名
- **🌐 多语言界面**：简体中文、繁体中文、日语、韩语
- **🚀 一键部署**：`deploy.sh` 构建 → 打包 → 部署全流程自动化
- **⚙️ 技术栈现代化**：Spring Boot 2.2.6→4.1.1、Java 8→25、Vue 2.6→3.4、Vite 5、element-plus

| 在线站点 | 仓库地址 | 上游项目 |
| :---: | :---: | :---: |
| [https://oj.lzdogbro.top](https://oj.lzdogbro.top) | [https://github.com/lzdogbro/BROJ](https://github.com/lzdogbro/BROJ) | [HimitZH/HOJ](https://github.com/HimitZH/HOJ) |

### 注意事项

1. **建议使用 CentOS 8 以上或 Ubuntu 16.04 以上的操作系统**，否则判题机（JudgeServer）可能无法正常启动。
2. **若必须使用 CentOS 7 系统**，部署前请先阅读文档说明：[https://docs.hdoi.cn/deploy/faq/](https://docs.hdoi.cn/deploy/faq/)
3. **服务器配置建议 2 核 4G 以上**，以保证服务的正常启动与运行。实测单体部署常驻内存约 **1.67 GiB**（默认配置约 2.0 GiB）；若只有 2 核 2G，请先按 [资源占用与内存调优](docs/docs/deploy/resource-tuning.md) 拆分判题机。
4. **尽量避免使用突发性能或共享型云服务器实例**，可能造成评测时间计量不准确。
5. 有任何部署问题或项目 bug 请发 issue。
6. 本项目基于 HOJ 二次开发，遵循原项目协议；页面底部的 Powered by 请保留指向 HOJ 本仓库地址，感谢上游作者。


---

## 二、部署指南

这一章讲清楚怎么把 BROJ 跑起来。**先花 10 秒判断你属于哪种情况**，再按对应步骤走即可。

### 2.0 两种部署场景

| | 场景 A：本机 / 开发机 | 场景 B：云端生产机 |
|---|---|---|
| 机器上有什么 | 源码 + Docker | 只有部署包目录（**没有源码、没有 deploy.sh**） |
| 什么时候用 | 改完代码想立刻跑起来看效果 | 正式上线、或换一台干净机器部署 |
| 用什么 | `deploy.sh` | `build-cloud-bundle.sh`（本地打包）→ 上传 → `docker compose up -d --build` |

---

### 2.1 环境准备

| 依赖 | 要求 | 什么时候需要 |
|---|---|---|
| Docker | 20.10+ | 两个场景都要 |
| Docker Compose | v2（`docker compose`） | 两个场景都要 |
| JDK + Maven | JDK 25、Maven 3.6+ | 仅场景 A（本机构建，Boot 4.1 需 JDK 25） |
| Node.js | ≥ 18（推荐 26） | 仅场景 A（构建前端，Vite 5） |

> 系统建议 CentOS 8+ / Ubuntu 16.04+，配置 2 核 4G 以上（实测常驻内存约 1.67 GiB，见 [资源占用与内存调优](docs/docs/deploy/resource-tuning.md)）。判题机（JudgeServer）对内核较敏感，内核过老可能无法启动。

---

### 2.2 场景 A：本机部署（deploy.sh）

**一条命令搞定首次部署：**

```bash
./deploy.sh deploy   # = build（构建）→ init（初始化目录）→ sync（同步产物）→ up（启动容器）
```

完成后访问 `http://localhost:8003`。

**命令速查表：**

| 命令 | 作用 |
|---|---|
| `./deploy.sh`（无参数） | 进入交互式部署向导（选单机/分布式、密钥、IP、端口、备份恢复；回车 = 默认确认） |
| `./deploy.sh deploy`（默认） | 完整流程：构建 → 初始化 → 同步 → 启动 |
| `./deploy.sh build` | 仅构建后端 JAR + 前端 dist |
| `./deploy.sh init` | 初始化 myhoj-deploy 目录结构 |
| `./deploy.sh sync` | 仅同步构建产物到 myhoj-deploy |
| `./deploy.sh up` | 仅启动容器 |
| `./deploy.sh down` | 仅停止容器 |
| `./deploy.sh restart` | 重启容器（down + up，含重新构建） |
| `./deploy.sh status` | 查看容器状态 |
| `./deploy.sh judgeserver` | 仅热替换 JudgeServer JAR（不重建镜像，适合只改判题逻辑时快速生效） |

**可选环境变量：**

```bash
export MYHOJ_DEPLOY_DIR=/path/to/myhoj-deploy         # 部署目录（默认 ../myhoj-deploy）
export BACKEND_JAR_NAME=hoj-backend-4.6.jar           # 后端 JAR 名
export JUDGE_SERVER_JAR_NAME=hoj-judgeServer-4.6.jar  # 判题 JAR 名
```

---

### 2.3 场景 B：云端生产部署（自包含部署包）

云端机器只有 `myhoj-deploy` 目录，**没有源码、没有 deploy.sh**。部署分三步：本地打包 → 改配置 → 云端一条命令启动。

**第 1 步（本地）：打包**

```bash
./build-cloud-bundle.sh              # 完整：生成目录 + 复制数据 + 打 tarball
./build-cloud-bundle.sh --no-tar     # 只生成目录，不打包
./build-cloud-bundle.sh --skip-data  # 跳过数据目录复制（云端自行恢复数据）
```

脚本做了什么：
1. 在 `../myhoj-deploy-cloud` 生成全新的自包含目录（**不会碰你现有的 `myhoj-deploy`**，有路径安全检查）；
2. 同步后端 jar、判题 jar（→ `app.jar`）、前端 dist、滚榜、`hoj.sql`、表结构迁移脚本；
3. 复制 `hoj/` 数据目录（用 `sudo cp -a` 保留属主/权限，mysql 数据目录对 owner 敏感）；
4. 打包成 `../myhoj-deploy-cloud.tar.gz`。

**第 2 步（本地）：改密码**

打开 `myhoj-deploy-cloud/standAlone/.env`，把占位的密钥改成真实值：
- `JWT_TOKEN_SECRET` / `JUDGE_TOKEN`
- `MYSQL_ROOT_PASSWORD` / `REDIS_PASSWORD` / `NACOS_PASSWORD`

**第 3 步（云端）：上传 + 一条命令部署**

```bash
tar xzf myhoj-deploy-cloud.tar.gz
cd myhoj-deploy-cloud/standAlone
docker compose up -d --build
```

这一条命令会自动完成：
- build 后端 / 前端 / 判题机 / 迁移容器；
- MySQL 就绪后**自动应用表结构迁移**（只改结构、不碰数据）。

---

### 2.4 部署包目录结构

```
myhoj-deploy/
├── standAlone/             # 单机部署（一台机器跑全部服务）
│   ├── docker-compose.yml
│   └── .env                # 密码 / token 在这里改
├── distributed/            # 分布式部署（主服务与判题机分离）
├── src/                    # 各容器的构建上下文
│   ├── backend/            # 后端
│   ├── frontend/           # 前端 nginx
│   ├── judgeserver/        # 判题机（远程基础镜像 + 二开 jar）
│   ├── mysql/              # MySQL（含 hoj.sql 初始化）
│   ├── mysql-checker/      # 表结构迁移容器
│   └── rsync/              # 评测数据同步
└── hoj/                    # 数据持久化目录（testcase / file / mysql / judge）
```

---

### 2.5 数据卷与数据库组织

持久化数据全部落在 `myhoj-deploy/hoj/`（即 compose 里的 `HOJ_DATA_DIRECTORY`），**五种性质的数据混在一起**，备份 / 还原前必须分清：

```
hoj/                                # 数据持久化根
├── data/
│   ├── mysql/data/                 # ★ MySQL 数据库本体（挂到容器 /var/lib/mysql）
│   │   ├── hoj/                    #    业务库 hoj（用户、题目、提交、比赛…）
│   │   ├── nacos/                  #    配置库 nacos（config_info、users…）
│   │   └── ibdata1 / *.ibd / …     #    InnoDB 物理文件
│   └── redis/data/                 # ★ Redis 持久化（挂到容器 /data）
│       ├── dump.rdb                #    RDB 快照
│       └── appendonlydir/          #    AOF 追加日志
├── file/                           # 业务文件（挂到后端 /hoj/file）
│   ├── avatar/                     #    用户头像
│   ├── carousel/                   #    首页轮播图
│   └── md/                         #    题目 / 公告富文本
├── testcase/problem_XXXX/          # 判题测试数据 .in/.out（后端 + 判题机共享）
├── judge/
│   ├── spj/                        #    特判程序（被 DB 引用）
│   ├── interactive/                #    交互题 checker（被 DB 引用）
│   ├── run/                        #    判题运行临时目录（可丢）
│   └── log/                        #    判题日志（可丢）
└── log/
    ├── backend/                    #    后端日志（可丢）
    └── judgeserver/                #    判题机日志（可丢）
```

**关键结论：**

1. **数据库的「真身」是 SQL dump，不是卷里的 `.ibd`。** `data/mysql/data` 的 InnoDB 物理文件把 root 密码、nacos 用户密码都烧在里面。整卷还原它 = 把旧密码一起盖回来；而 `.env` 的 `MYSQL_ROOT_PASSWORD` 可能已重新生成，两边对不上 → Nacos / 后端连库报 `Access denied`。
2. **MySQL 用 SQL dump 还原、Redis 不还原、文件用卷 tarball 还原：**
   - **MySQL** → 用 `mysqldump` 备份（`backup/hoj_*.sql` 或服务器发送的 `hoj_*_mysql_*.zip`，ZIP 内可带目录，但仅一个非空 SQL），走 `deploy.sh` 的 `restore_database_backup`。按文件名中的备份时间选择最新一份，使用 Python 3 校验并读取 ZIP 后再清库；自动用 `.env` 重建 root 密码 + nacos schema/user + 回灌 `hoj-test.yml` / `hoj-prod.yml`。已有部署可运行 `./deploy.sh up` 并确认数据库恢复，详见 [备份恢复说明](docs/docs/deploy/how-to-backup.md)。
   - **Redis** → 纯缓存（会话 / 验证码 / 临时状态），**无需还原**，删掉重建即可。
   - **文件**（file / testcase / judge 的 spj+interactive）→ 用卷 tarball（`backup/hoj_*.tar.gz`）还原，但解包时**排除 `hoj/data`**。
3. **MySQL 里有两个库**：`hoj` 是业务库；`nacos` 是配置中心，其 `config_info` 表存的是 `hoj-test.yml`（本地）/ `hoj-prod.yml`（云端），后端靠它拿 `hoj.db.*` / `hoj.redis.*` 等真实凭据。
4. **一致性**：`testcase/*.in/.out` 必须和 `hoj` 库的 `problem` / `problem_case` 行对得上，否则判题报 `test case has not found`。文件卷与 SQL dump 应尽量是同一时点的快照（备份时先 `mysqldump` 再 `tar`）。

---

### 2.6 端口对照

| 服务 | 宿主端口 | 容器端口 | 说明 |
|---|---|---|---|
| 前端 Nginx | 8003 | 80 | 网站入口 |
| 后端 API | 6688 | 6688 | DataBackend |
| 判题机 | 8088 | 8088 | JudgeServer |
| MySQL | 3391 | 3306 | |
| Nacos | 8849 | 8848 | |
| Redis | 6380 | 6379 | |

---

### 2.7 数据库迁移（重要）

升级到含 PK / 私聊 / 作业 / 微信家长绑定 / 在线状态功能的版本，需要执行四张增量脚本（按顺序）：
- `sqlAndsetting/hoj-pk-chat-update.sql` —— PK 对战 + 私聊
- `sqlAndsetting/hoj-assignment-update.sql` —— 作业功能（7 张新表 + judge 表加 aid 列）
- `sqlAndsetting/hoj-wechat-update.sql` —— 微信家长绑定（wechat_user / parent_binding / wechat_subscribe_quota）
- `sqlAndsetting/hoj-presence-update.sql` —— 用户在线状态（user_presence_setting 表，隐身偏好）

**迁移特点：**
- **幂等**：脚本是 `CREATE TABLE IF NOT EXISTS` + 查 `information_schema` 的存储过程，重复执行也安全；
- **只改结构、不碰数据**：迁移脚本带安全护栏，一旦含 `DROP TABLE` / `TRUNCATE` / `DELETE` / `INSERT` / `UPDATE` 会直接拒绝执行；
- **自动执行**：场景 A 由 `deploy.sh` 自动应用，场景 B 由 `hoj-mysql-checker` 容器在 MySQL 就绪后自动应用；手动升级请按上面顺序依次 source。

---

### 2.8 常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| 访问报 502，日志里 `connect() failed (111: Connection refused) while connecting to upstream http://127.0.0.1:8003` | 前端容器没起来（8003 无监听） | `docker compose ps -a` 看前端状态，`docker compose logs hoj-frontend` 看报错；常见是 build 失败或 8003 被占用 |
| 提交全部 "Submitted Failed"，但每个测试点都 AC | Lombok ≥1.16.20 反序列化 bug（已修复） | 确认根目录 `lombok.config` 有 `lombok.anyConstructor.addConstructorProperties = true` |
| 判题报 `test case has not found` | 题目测试数据文件丢失，或与 DB `problem_case` 行不对应 | 见上文 2.5「数据卷与数据库组织」的「一致性」说明 |

---

### 附：官方部署方式（不含二开功能）

如果只想跑原版 HOJ（不含 PK / 私聊 / 作业等二开功能），也可直接用官方 hoj-deploy 仓库：

- 部署文档：[https://docs.hdoi.cn/deploy/docker](https://docs.hdoi.cn/deploy/docker)
- 部署仓库：[https://gitee.com/himitzh0730/hoj-deploy](https://gitee.com/himitzh0730/hoj-deploy)

> ⚠️ 官方 hoj-deploy 使用官方 Docker 镜像，**不包含**二开功能。要用二开版本，请走上面的场景 A / B。

---

## 三、二次开发新增功能详情

### PK 对战（1v1 实时编程对战）

两个用户在同一道题目上进行限时编程对战（20 分钟），先通过评测（AC）者获胜。支持：

- **快速邀请**：在题目页面邀请其他用户进行 PK 对战
- **实时对战页**：左右分屏，左侧题目描述，右侧在线编辑器，顶部实时倒计时
- **积分系统**：胜者 +10 分，败者 -2 分，平局积分不变，积分展示在用户主页
- **历史记录**：查看个人所有 PK 对战历史，包括胜负详情和积分变化
- **计时与超时**：20 分钟倒计时，超时自动判为平局
- **认输机制**：支持主动认输，实时结束对战

### 私聊系统（用户间即时通讯）

用户之间可以进行一对一私信交流，与站内消息系统互补。支持：

- **联系人列表**：自动显示曾有过对话的用户，展示最后一条消息和未读计数
- **实时消息**：发送和接收私聊消息，通过轮询自动刷新
- **未读提醒**：导航栏「私聊」未读时闪烁，并交替显示发送者用户名
- **便捷操作**：回车直接发送、Shift+回车换行，消息内容保留换行
- **便捷入口**：可在用户主页直接发起私聊

### 题单系统（训练模块重构）

原「训练」模块重构为「题单」，作为导航「练习」下拉下的核心模块，支持：

- **公开 / 私有题单**：私有题单需密码访问
- **分类与搜索**：题单分类管理、关键词搜索
- **题单详情**：题单编号、简介、权限、排序
- **后台管理**：创建 / 编辑 / 删除题单，管理题单题目列表

### 论坛系统（讨论区重构）

原「讨论区」重构为「论坛」，以「帖子」为核心组织内容：

- **帖子发布**：帖子可关联题目 ID（如 `P1000`），形成题目讨论
- **互动**：帖子点赞、评论、回复
- **内容治理**：帖子举报、后台论坛管理（查看 / 删除）
- **灵活开关**：后台可配置是否开启比赛论坛区

### 作业功能

导航栏新增「作业」入口（路由 `/assignment`），用于课程作业的发布与提交。已完成学生端与管理端前后端、提交判定链路。

- **学生端**：作业列表、作业详情（标题、必做/选做、起止时间、进度条）、作业题目列表（每题 AC 状态）、作业内提交
- **管理端**：学生组管理（增删改查、添加/移除成员）、作业管理（新建草稿 / 一步发布 / 编辑 / 发布 / 延期 / 删除）
- **下发对象**：按学生组下发（可多选）+ 手动追加学生，并可从组内排除个别学生（被排除者不布置该作业）
- **发布后编辑**：已发布作业仍可修改标题 / 说明 / 必做状态 / 时间窗 / 题目集（不改变发布状态，不影响历史提交）
- **完成判定**：AC 制——作业内题目通过评测即计为完成，完成快照在作业发布时定格，不随后续提交回写
- **时间窗**：起止时间动态推导（未开始 / 进行中 / 已结束），不引入定时任务
- **权限隔离**：root 全局可见、admin 仅见自己创建的作业、problem_admin 只读

> 📌 **已完成**：阶段 3 导航栏角标 + 未完成数闪烁通知（未完成数轮询接口 `/api/get-assignment-unfinished-count`）；阶段 4 微信家长侧（登录 / 扫码绑定 / 订阅推送 / 家长看板，详见 `docs/微信后端接口-更新设计.md`）。

> 📌 **提示**：升级到包含 PK、私聊、作业、微信家长绑定、在线状态功能的版本需要执行数据库增量脚本 `hoj-pk-chat-update.sql`、`hoj-assignment-update.sql`、`hoj-wechat-update.sql`、`hoj-presence-update.sql`（按顺序）。使用 `deploy.sh` 部署时会自动应用；手动升级请自行按顺序执行。

### 题目难度体系（洛谷 8 档）

「难度」由原来的 简单/中等/困难/T1~T4 七个标签，改为与洛谷一致的 **8 档**：

| 档位 | 颜色 | 档位 | 颜色 |
|---|---|---|---|
| 入门 | `#FE4C61` 红 | 提高 | `#13C2C2` 青 |
| 普及- | `#F39C11` 橙 | 提高+/省选- | `#3498DB` 蓝 |
| 普及 | `#FFC116` 黄 | 省选/NOI- | `#9D3DCF` 紫 |
| 普及+/提高- | `#52C41A` 绿 | NOI/NOI+/CTS | `#0E1D69` 黑 |

- 题目列表顶部的「难度」行改为直接按这套标签**单选**筛选（多标签是 AND 语义，选两档必然为空集，因此设计为单选）
- 标签菜单里不再重复展示「难度」分类
- 题目表 `problem.difficulty` 同步改为 **0~7**（0=入门 … 7=NOI/NOI+/CTS），与标签一一对应；前端 `PROBLEM_LEVEL` 也是这 8 档，题目详情页「难度」徽标、管理端编辑下拉、个人主页「难度统计」全部统一。旧语义 0/1/2 = 简单/中等/困难 **已废止**
- OI 排行榜展示分 `0.1*分数 + 2*难度` 里的「难度」现在取 0~7（入门 0 分、NOI 14 分）；只影响页面展示，后端比赛计分仍用 `io_score`
- 落库脚本：`sqlAndsetting/hoj-difficulty-luogu.sql`，建标签 + 全库 1668 题的 `problem_tag` 与 `problem.difficulty`，**幂等**（可反复执行）
- 该脚本含 INSERT/UPDATE/DELETE，不属于表结构增量，**不随 `deploy.sh` 自动执行**（deploy 的迁移护栏只放行 DDL）

> ⚠️ **数据卷恢复后必须重跑**：`tag` / `problem_tag` / `problem.difficulty` 都是业务数据，从数据卷或 SQL 备份还原后，难度会退回旧的 简单/中等/困难/T1~T4。重跑一次即可恢复 8 档：
>
> ```bash
> docker exec -i hoj-mysql sh -c 'exec mysql -u root -p"$MYSQL_ROOT_PASSWORD" hoj' \
>   < sqlAndsetting/hoj-difficulty-luogu.sql
> ```
>
> 来源归一脚本 `sqlAndsetting/hoj-problem-source-sync.sql` 也建议在恢复后重跑（幂等）：
>
> ```bash
> docker exec -i hoj-mysql sh -c 'exec mysql -u root -p"$MYSQL_ROOT_PASSWORD" hoj' \
>   < sqlAndsetting/hoj-problem-source-sync.sql
> ```
>
> 判档标准与逐题结论在维护机本地目录 `broj-patch/cls/`（`RUBRIC.md` + `batch*.tsv` + `build_sql.py`），脚本本身由它们生成，仓库里只存最终 SQL。

### 题目列表筛选与排序增强

- **标签筛选**：一级为标签分类、二级为该分类下的标签，点选后不关闭面板可连续多选；标签后显示题目数，0 题的标签置灰；空结果时给出可读提示
- **来源行**：把「来源」分类下的标签（一本通在线评测 / 赵老师原创 / 学生投稿 / USACO / 蓝桥等考 / 等级考试 / 月赛 / GESP / noip复赛 / 山东CSP）提到独立一行单选，**按 `problem.source` 文本精确匹配**（不再走 problem_tag 关联）；标签菜单、右栏标签卡片、题目行的标签列都不再展示「来源」
- **来源归一**：`sqlAndsetting/hoj-problem-source-sync.sql` 把每道题的「来源」标签名写进 `problem.source`（无来源标签的保持原值），`get-problem-list` 新增 `source` 参数做精确匹配；重复执行无副作用
- **已选行**：选中标签后表格上方多出一行「已选」（不再复用「标签」标题，位于来源行下方），列出当前生效的 chip，点 × 即取消该条件
- **行序**：题库 → 难度 → 标签 → 来源 → 已选（已选行仅在有筛选时出现）
- **表头排序**：「题目ID」与「AC 通过率」二选一（空心＝未选、实心＝已选）；切换到另一列时题目ID 默认升序、AC 通过率默认降序，同一列再次点击切换升降序。排序在后端执行（`get-problem-list` 新增 `sort` 参数），因此对全量分页有效

---

## 四、项目结构

```
HOJ/
├── hoj-springboot/          # 后端 Spring Boot 微服务
│   ├── api/                 # 公共 API 模块（实体类、通用工具）
│   ├── DataBackup/          # 核心业务模块（数据服务）
│   └── JudgeServer/         # 判题服务（沙箱评测）
├── hoj-vue/                 # 前端 Vue 项目
├── hoj-scrollBoard/         # 滚榜独立页面
├── sqlAndsetting/           # 数据库脚本与配置文件
├── docs/                    # 文档源文件
└── sandbox/                 # 判题沙箱相关
```

---

## 五、更新日志

| 时间         | 内容                                       | 更新者           |
| ---------- | ---------------------------------------- | ------------- |
| 2020-10-26 | 正式开发                                     | Himit_ZH      |
| 2021-04-10 | 首次上线测试                                   | Himit_ZH      |
| 2021-04-15 | 判题调度 2.0 解决并发问题                            | Himit_ZH      |
| 2021-04-16 | 重构解耦 JudgeServer 判题逻辑，添加部署文档               | Himit_ZH      |
| 2021-04-19 | 加入 rsync 实现评测数据同步，修复一些已知的 BUG               | Himit_ZH      |
| 2021-04-24 | 加入题目模板，修改页面页脚                            | Himit_ZH      |
| 2021-05-02 | 修复比赛后管理员重判题目导致排行榜失效的问题                   | Himit_ZH      |
| 2021-05-09 | 添加公共讨论区，题目讨论区，比赛评论                       | Himit_ZH      |
| 2021-05-12 | 添加评论及回复删除，讨论举报，调整显示时间                    | Himit_ZH      |
| 2021-05-16 | 完善权限控制，讨论管理员管理，讨论删除与编辑更新                 | Himit_ZH      |
| 2021-05-22 | 更新 docker-compose 一键部署，修正部分 bug             | Himit_ZH      |
| 2021-05-24 | 判题调度乐观锁改为悲观锁                             | Himit_ZH      |
| 2021-05-28 | 增加导入导出题目，增加用户页面的最近登录，开发正式结束             | Himit_ZH      |
| 2021-06-02 | 大更新，完善补充前端页面，修正判题等待超时时间，修补一系列 bug         | Himit_ZH      |
| 2021-06-07 | 修正特殊判题，增加前台 i18n                          | Himit_ZH      |
| 2021-06-08 | 添加后台 i18n，路由懒加载                           | Himit_ZH      |
| 2021-06-12 | 完善比赛赛制，具体请看在线文档                          | Himit_ZH      |
| 2021-06-14 | 完善后台管理员权限控制，恢复 CF 的 vjudge 判题                | Himit_ZH      |
| 2021-06-25 | 丰富前端操作，增加 POJ 的 vjudge 判题                    | Himit_ZH      |
| 2021-08-14 | 增加 SPJ 对 testlib 的支持                       | Himit_ZH      |
| 2021-09-21 | 增加比赛打印功能、账号限制功能                          | Himit_ZH      |
| 2021-10-05 | 增加站内消息系统——评论、回复、点赞、系统通知的消息，优化前端          | Himit_ZH      |
| 2021-10-06 | 美化比赛排行榜，增加对 FPS 题目导入的支持                    | Himit_ZH      |
| 2021-12-09 | 美化比赛排行榜，增加外榜、打星队伍、关注队伍的支持                | Himit_ZH      |
| 2022-01-01 | 增加公开训练和公开训练（题单）                          | Himit_ZH      |
| 2022-01-04 | 增加交互判题、重构 JudgeServer 的三种判题模式（普通、特殊、交互）    | Himit_ZH      |
| 2022-01-29 | 重构 Remote Judge，增加 AtCoder、SPOJ 的支持         | Himit_ZH      |
| 2022-02-19 | 修改首页前端布局和题目列表页                           | Himit_ZH      |
| 2022-02-25 | 支持 PyPy2、PyPy3、JavaScript V8、JavaScript Node、PHP | Himit_ZH      |
| 2022-03-12 | 后端接口全部重构，赛外榜单增加缓存                        | Himit_ZH      |
| 2022-03-28 | 合并冷蕴提交的团队功能                              | Himit_ZH、冷蕴   |
| 2022-04-01 | 正式上线团队功能                                 | Himit_ZH、冷蕴   |
| 2022-05-29 | 增加在线调试、个人主页提交热力图                         | Himit_ZH      |
| 2022-08-06 | 增加题目标签的分类管理（二级标签）                        | Himit_ZH      |
| 2022-08-21 | 增加人工评测、取消评测                              | Himit_ZH      |
| 2022-08-30 | 增加 OI 题目的 subtask、ACM 题目的'遇错止评'模式            | Himit_ZH      |
| 2022-10-04 | 增加比赛奖项配置，增加 ACM 赛制的滚榜                      | Himit_ZH      |
| 2022-11-14 | 增加题目详情页专注模式，优化首页布局                       | Himit_ZH      |
| 2023-05-01 | 增加题目评测支持文件 IO                             | Himit_ZH      |
| 2023-06-11 | 增加允许比赛结束后提交                              | Himit_ZH      |
| 2023-06-27 | 支持 Ruby、Rust                              | Himit_ZH      |
| 2024-03-13 | 支持 LibreOJ 的远程评测                           | Himit_ZH、Nine |
| 2025-06-25 | 增加实名认证相关的邮件发送功能                           |             |
| 2026-06-03 | **Fork到BROJ**：对HOJ进行二次开发                     |  lzdogbro   |
| 2026-06-10 | **新增私聊功能**：用户间一对一私信交流，联系人列表，未读消息提醒       |  lzdogbro   |
| 2026-06-18 | **新增 PK 对战功能**：1v1 实时编程对战，限时 20 分钟，积分排名系统   |  lzdogbro   |
| 2026-09-02 | **题单/论坛重构**：训练改名题单（公开/私有、密码、分类），讨论区改名论坛（帖子、关联题目、举报），导航新增作业入口，私聊未读闪动优化 |  lzdogbro   |
| 2026-09-03 | **作业功能**：学生组管理、作业发布/提交链路、AC 制完成判定（学生端前后端 + 管理端后端 API）；deploy.sh 支持多数据库迁移与 JudgeServer 热替换 |  lzdogbro   |
| 2026-09-03 | **云端自包含部署**：build-cloud-bundle.sh 一键打包部署包，judgeserver/mysql-checker 纳入 compose 本地构建，数据库迁移只改结构不碰数据 |  lzdogbro   |
| 2026-09-09 | **作业功能增强**：已发布作业支持全量编辑（标题/说明/必做/时间窗/题目集）；下发作业时支持从学生组内排除个别学生 |  lzdogbro   |
| 2026-09-20 | **全栈现代化重构**：后端 Boot 2.2.6→4.1.1 / Java 8→25 / Spring Cloud 2025.1.3 / SCA 2025.1.0.0 / MyBatis-Plus 3.5.16 / Shiro 3.0.0 / springdoc 3.1.1；前端 Vue 2.6→3.4、Vue CLI→Vite 5、element-ui→element-plus |  lzdogbro   |
| 2026-09-20 | **部署脚本增强**：交互式部署向导（单机/分布式、空回车默认确认）、备份还原重构（数据卷/SQL 双通道，`backup/` 统一管理）、Nacos 配置自动回灌 |  lzdogbro   |
| 2026-09-23 | **用户在线状态**：对外 online / busy / offline 三态 + 隐身偏好（`user_presence_setting` 表），心跳保活与 Redis 连接集合，PK 邀请前置在线校验（详见 `docs/用户在线状态实现.md`） |  lzdogbro   |
| 2026-09-23 | **对战大厅**：导航栏「对战」入口（`/battle`），在线对手筛选、随机/自选选题、60 秒邀请倒计时、战绩复用 |  lzdogbro   |
| 2026-09-23 | **密码安全 + CI + 部署加固**：登录密码 MD5→BCrypt 平滑迁移（老账号兼容登录）；新增 GitHub Actions CI（后端 Boot4/Java25 + 前端 Vue3/Vite）；备份还原加固 |  lzdogbro   |
| 2026-10-29 | **分支结构重组**：`master` 切至全栈现代化新版（Boot 4 / Java 25 / Vue 3），旧技术版本归档至备份分支 `legacy/boot2-vue2`；CI 收窄为仅 `master` |  lzdogbro   |
| 2026-12-02 | **难度体系重构**：难度标签改为洛谷 8 档（入门 → NOI/NOI+/CTS），全库 1528 题按题面重新定档；题目列表「难度」行改为按标签单选筛选 |  lzdogbro   |
| 2026-12-02 | **难度体系重跑**：数据卷恢复把难度标签冲回旧 3 档 + T1~T4，已按入库脚本 `sqlAndsetting/hoj-difficulty-luogu.sql` 重建 8 档；新判 140 题（PYREG / CCLS / LQPY 等新增题），全库 **1668 题**全覆盖 |  lzdogbro   |
| 2026-12-02 | **难度口径彻底统一**：`problem.difficulty` 由 0/1/2（简单/中等/困难）改为 0~7 对应洛谷 8 档，前端 `PROBLEM_LEVEL` 同步 8 档；详情页难度徽标、管理端难度下拉、个人主页难度统计、OI 展示分全部一致；落库脚本一并写 `problem.difficulty` |  lzdogbro   |
| 2026-12-02 | **列表筛选与排序**：标签筛选改为两级菜单（分类→标签，带题目数、0 题置灰、空结果提示）；表头「题目ID / AC 通过率」二选一排序，后端新增 `sort` 参数，全量分页生效 |  lzdogbro   |
| 2026-12-02 | **筛选行重构**：「来源」标签从两级菜单提到独立一行（单选，含颜色），标签菜单不再展示该分类；已选 chip 行改名「已选」并移到第 5 行 |  lzdogbro   |
| 2026-12-02 | **来源统一到 problem.source**：832 道有来源标签的题把标签名写入 `problem.source`（34 道原文本被规范覆盖，旧值已备份）；`get-problem-list` 新增 `source` 精确匹配参数，来源行改按文本筛选；标签菜单/右栏/题目标签列不再展示来源标签 |  lzdogbro   |
| 2026-12-02 | **资源调优**：JVM（`-Xmx`/`MaxMetaspaceSize`/`MALLOC_ARENA_MAX`）、MySQL 关闭 performance_schema、Casdoor `GOGC/GOMEMLIMIT`、Redis 上限，单体部署常驻内存 2.01 → **1.67 GiB**（详见 `docs/docs/deploy/resource-tuning.md`）；修复 SPJ 沙箱异常时 NPE 导致判题任务无限重试 |  lzdogbro   |

---

## 六、部分截图

**以下截图页面均支持中英文国际化，点击底部的转换即可全网站切换，包括后台管理，同时浏览器会记住本次选择的语言。**

### 1. 首页

> 首页页面

![首页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/7409e6b5def6438385ddd59589afeb83.png)

> 首页英文

![首页英文](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/f6792ddc05f34527bdf744fa4d6d5c88.png)

### 2. 站内消息

> 站内消息系统

![站内消息系统](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/a1a83ff01be84406954537e2ab78d999.png)

![站内消息系统](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/513e7e37f52f48518c2fa1bf14eeea99.png)

### 3. 题目

> 题目列表页

![题目列表页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/0ee61f329e094592b0a0cff55d12b404.png)

> 题目详情页

![题目详情页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/9f872dc1974f45c389e084f0e31a5217.png)

### 4. 训练

> 训练列表页

![训练列表页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/58ac74824fcf4963810beea7ba1203b9.png)

> 训练题目列表页

![训练题目列表页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/b366a6a628984995b57a49c565a2ec47.png)

### 5. 比赛

> 比赛列表页

![比赛列表页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/00a0438a576d43edbab676b829a38922.png)

**比赛以西南科技大学某届新生赛截图为例**

> 比赛详情首页

![比赛详情页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/50026bde6dd64cd5929b38f8ecc6e72e.png)

> 比赛题目列表页

![比赛题目列表](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/8646fc212b5c47e9b35e60634cfc8d6a.png)

> 比赛排行榜

- ACM 比赛

  ![比赛排行榜](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/c50140e3b73d482d82ca6f13f47aa080.png)

- OI 比赛

  ![oi排行榜](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/67f6262854bb44efa70c374f1f156166.png)

- 滚榜

  ![滚榜](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/8f8258babd3f43f78802144e7ecf18fe.png)

### 6. 评测

> 提交列表页

![提交列表](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/20210609213021223.png)

### 7. 排行榜

> 排行榜

![排行榜](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/407ad16361f34b44a282b07af68825e0.png)

### 8. 团队

> 团队列表页

![团队列表页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/7988504326c843ef94e937a2b4f32f03.png)

> 团队题目列表页

![团队题目列表页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/2c05e44f5a464381b9a357aff37b0086.png)

### 9. 讨论

> 公共讨论区

![公共讨论区](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/20210513134216723.png)

> 评论组件

![评论组件](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/20210513142826730.png)

### 10. 个人主页

> 个人首页

![个人首页](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/7d3e99dbc6fe4739a0720fcc019b2b6e.png)

> 个人设置页

![个人设置](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/971566eeac674d388b9f5d6064286e14.png)

### 11. 管理后台

> 管理后台首页

![管理后端](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/9b9674c0f30a441bb200a32756f24d2c.png)

### 12. 手机端

> 部分手机端显示

![手机端](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/c7b3648217af4899bedf7f7d804968ba.png)

![评论区](https://cdn.jsdelivr.net/gh/HimitZH/HOJ/docs/docs/.vuepress/public/20210509233845230.png)

### 13. 私聊系统（新增 🆕）

![私聊界面](images/chat.png)

### 14. PK 对战（新增 🆕）

> PK 对战页面：左右分屏（题目 + 编辑器），顶部显示双方玩家信息与倒计时

![可以在题目界面跳转](images/pk-invite.png)
![PK 对战页面](images/pk-battle.png)

> PK 历史记录：查看个人所有对战记录，包括胜负详情和积分变化

![历史记录](images/pk-history.png)

## 七、参与贡献

欢迎提交 Issue 和 Pull Request！如有任何问题，欢迎联系我（狗哥 lzzhaoning@163.com）,感谢您的关心。

**致谢**：本项目基于 [HimitZH/HOJ](https://github.com/HimitZH/HOJ) 进行二次开发，感谢 [HimitZH](https://github.com/HimitZH) 提供的优秀原项目，以及所有贡献者的辛勤付出。
