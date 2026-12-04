# 资源占用与内存调优

本文记录单体部署下各组件的**实测**资源占用、已应用的调优项，以及面向低配云主机（2 核 2G）的取舍建议。数据来自 1528 道题、约 1.8 万条提交的真实实例。

## 一、实测占用

| 容器 | 默认配置 | 调优后 | 说明 |
|---|---|---|---|
| hoj-backend | 731 MiB | **552 MiB** | JVM，堆上限 320m |
| hoj-judgeserver | 558 MiB | **512 MiB** | JVM，堆上限 256m |
| hoj-nacos | 439 MiB | 426 MiB | JDK 8，非堆占大头 |
| hoj-mysql | 296 MiB | **156 MiB** | 关闭 performance_schema 后大幅下降 |
| dog-casdoor | 105 MiB（峰值 568） | **31 MiB** | Go，限制了 GC 目标 |
| hoj-redis | 11 MiB | 11 MiB | 已加内存上限 |
| hoj-frontend | 11 MiB | 10 MiB | nginx 静态资源 |
| **合计** | **≈ 2.01 GiB** | **≈ 1.67 GiB** | 节省约 350 MiB（-17%） |

CPU 侧：空闲时除 Nacos 外各容器均低于 0.03 核；评测机是唯一会打满多核的组件（单次 C++ 提交 `g++ -O2` 实测约 1.45 秒独占 1 核，并发上限 `MAX_TASK_NUM=-1` 即核数+1）。

## 二、已应用的调优

### 1. JVM（backend / judgeserver）

`myhoj-deploy/standAlone/docker-compose.yml`：

```yaml
# hoj-backend
- JAVA_OPTS=-Xms192m -Xmx320m -XX:MaxMetaspaceSize=192m
- MALLOC_ARENA_MAX=2

# hoj-judgeserver
- JAVA_OPTS=-Xms192m -Xmx256m -XX:MaxMetaspaceSize=192m
- MALLOC_ARENA_MAX=2
```

原因：JVM 的实际堆使用只有 200 MiB 左右，但 RSS 高达 700 MiB——差额来自 glibc 的每线程 malloc arena、Metaspace、线程栈与 code cache。

- `MALLOC_ARENA_MAX=2`：抑制 arena 随核数膨胀
- `-XX:MaxMetaspaceSize`：给元空间设上限，避免长期缓慢增长
- 堆上限按实际使用量留足余量后收紧

### 2. MySQL

MySQL 的配置分两个文件挂载，职责分开：

| 文件 | 挂载到 | 作用 |
|---|---|---|
| `mysql-base.cnf` | `/etc/mysql/conf.d/mysql.cnf` | 覆盖镜像内置配置，**只为消除废弃参数告警** |
| `mysql-override.cnf` | `/etc/mysql/conf.d/zz-override.cnf` | 本项目的调优项（`zz-` 前缀保证最后加载、优先级最高） |

```yaml
volumes:
  - ${HOJ_DATA_DIRECTORY}/data/mysql/data:/var/lib/mysql
  - ./mysql-base.cnf:/etc/mysql/conf.d/mysql.cnf:ro
  - ./mysql-override.cnf:/etc/mysql/conf.d/zz-override.cnf:ro
```

`mysql-base.cnf` 相对镜像原文件只改了三处，都是为了消除 MySQL 8.0.3x 的启动告警：

```ini
# default_authentication_plugin -> authentication_policy（8.0.34+ 新写法）
authentication_policy=mysql_native_password
# innodb_log_file_size -> innodb_redo_log_capacity（8.0.30+ 新写法，容量保持 64M）
innodb_redo_log_capacity=64M
# character-set-client-handshake=false 已废弃，直接删除（服务端仍以 utf8mb4 为准）
```

`mysql-override.cnf` 是调优项：

```ini
[mysqld]
performance_schema=OFF
max_connections=60
table_open_cache=600
```

依据：

- `performance_schema` 自身占用 **230.7 MB**（`events_statements_summary_by_digest` 40.3MB、`history_long` 14.4MB 等），而本库仅 99 MB 数据、也没有监控栈在采集它
- 历史最大并发连接只有 **25**，`max_connections=200` 明显过宽
- `memory/sql/TABLE` 已占 18 MB，`table_open_cache=4000` 远超所需
- **`innodb_buffer_pool_size` 保持 128M**：hoj 库 99.1 MB + nacos 0.5 MB 正好能全量缓存，降到 96M 反而引入磁盘读

:::warning 关闭 performance_schema 的影响

`performance_schema.*` 系列视图（各类性能剖析表）不可用；`SHOW PROCESSLIST`、`SHOW STATUS`、慢查询日志不受影响。若后续要接监控，删掉 override 挂载并重启 MySQL 即可恢复。

:::

### 3. Casdoor（Go）

`dogCasdoor/compose.yaml`：

```yaml
GOGC: "60"
GOMEMLIMIT: "160MiB"
```

Go 默认 `GOGC=100` 允许堆在两次 GC 之间翻倍，实测峰值曾冲到 568 MiB；限制后稳态约 31 MiB。

### 4. Redis

```yaml
command: redis-server --requirepass ... --appendonly yes --maxmemory 96mb --maxmemory-policy allkeys-lru
```

原来是 `maxmemory=0`（无上限），一旦缓存异常增长会直接吃满内存；现在超限按 LRU 淘汰。

## 三、无效的尝试（避免重复踩坑）

**Nacos 2.4.3 的 GC / 堆调优实测无效**，已全部回滚：

| 配置 | 常驻内存 |
|---|---|
| CMS + 384m + Xmn192m（镜像默认） | **439 MiB** |
| G1 + 256m（去掉 Xmn） | 612 MiB（更差） |
| CMS + 192m + Xmn96m | 523 MiB（也更差） |

原因：

1. JDK 8 的 G1 需要维护 remembered set，对这类小堆反而增加开销
2. 堆调小后 CMS 回收更频繁，碎片化更明显
3. Nacos 的常驻内存主要花在**非堆**部分，调堆意义有限

另外有一个坑：**CMS 与 G1 不能同时出现在命令行**——`JAVA_OPT_EXT` 追加 `-XX:+UseG1GC` 会直接报 `Conflicting collector combinations` 启动失败。Nacos 镜像把 CMS 参数写死在 `bin/docker-startup.sh` 里，环境变量覆盖不掉，只能改脚本或自建镜像。

结论：Nacos 保持镜像默认参数即可。

## 四、回滚方式

每处改动都在原目录留了 `.bak-时间戳` 备份：

```
myhoj-deploy/standAlone/docker-compose.yml.bak-<时间戳>
dogCasdoor/compose.yaml.bak-<时间戳>
```

回滚：拷回对应文件 → `docker compose up -d <服务>`（`restart` 不会重新读取环境变量，必须用 `up -d` 重建）。

## 五、面向 2 核 2G

调优后单体部署常驻约 **1.67 GiB**，而 2 核 2G 实际可用约 1.7 GiB（还要给系统和页缓存留 250–350 MiB），属于**贴边运行**，会频繁触发 swap。

| 方案 | 母机常驻 | 是否可行 |
|---|---|---|
| 全部放 2C2G | ~1.67 GiB | ❌ 贴边，频繁 swap |
| 拆出判题机 | **~1.17 GiB** | ✅ 推荐 |
| 再拆 Nacos | ~0.75 GiB | ✅ 但需改代码（配置中心 + 服务发现） |

**建议**：2 核 2G 只跑「frontend + redis + mysql + backend + nacos」，判题机放到另一台（1 核 2G 起步）。判题机的评测数据通过 rsync 同步，见 [多个判题机](/deploy/multi-judgeserver/)。

## 六、swap 回收

机器曾经内存紧张时，swap 会被占满。内存下调后可以回收：

```bash
sudo swapoff -a && sudo swapon -a
sudo sysctl -w vm.swappiness=10
# 持久化
echo 'vm.swappiness=10' | sudo tee -a /etc/sysctl.conf
```

## 七、各组件 JDK 版本

| 组件 | 运行时 JDK | 说明 |
|---|---|---|
| hoj-backend | JDK 25 | 与构建链一致 |
| hoj-judgeserver | JDK 25 | 启动判题主程序用 `/opt/java/openjdk` |
| hoj-nacos | JDK 8 | Nacos 2.4.3 官方要求 |

:::danger 不要直接删除判题机镜像里的 JDK 8

判题机镜像内还带有一份 JDK 8（`/usr/bin/javac`）。它**不是冗余**：`language` 表里 Java 题目的编译命令就是 `/usr/bin/javac {src_path} -d {exe_dir} -encoding UTF8`，删掉会导致 Java 题目无法评测。若要清理，必须先把 Java 评测工具链整体迁移到 JDK 25 并回归验证。

:::

## 八、日志落盘

后端的 `application-test.yml` 里写的是 `logging.file.path: ./hoj_backend`（容器内相对路径），而部署挂载的是 `/hoj/log/backend`，两者对不上，导致日志一直写在容器内部、**容器重建即丢失**。

修复方式是在 `JAVA_OPTS` 里显式指定路径（系统属性优先级高于 profile 里的 yml）：

```yaml
- JAVA_OPTS=-Xms192m -Xmx320m -XX:MaxMetaspaceSize=192m -Dlogging.file.path=/hoj/log/backend
```

改完重建后端，`application.log` / `error.log` 就会落回挂载卷。判题机的日志路径（`/judge/log/judgeserver`）本来就是对的，无需改动。

:::tip 验证方式

```bash
# 应能看到当日的 application.log
ls -lt /path/to/hoj/log/backend/*.log
```

:::
