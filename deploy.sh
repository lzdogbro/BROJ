#!/bin/bash
# =============================================================================
# HOJ (Hcode Online Judge) Deploy Script
# 用于构建项目并生成/更新 myhoj-deploy 部署目录
#
# 用法:
#   ./deploy.sh              # 构建并同步到 myhoj-deploy
#   ./deploy.sh build        # 仅构建后端 + 前端
#   ./deploy.sh init         # 初始化 myhoj-deploy 目录（首次部署）
#   ./deploy.sh sync         # 仅同步构建产物到 myhoj-deploy
#   ./deploy.sh deploy       # 完整构建 + 同步 + 重启容器
#   ./deploy.sh migrate      # 仅应用幂等数据库表结构迁移（不还原、不重启）
#   ./deploy.sh up           # 仅重启 docker-compose
#
# =============================================================================

set -e

# ---- 颜色输出 ----
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

log_info()  { echo -e "${GREEN}[INFO]${NC}  $1"; }
log_warn()  { echo -e "${YELLOW}[WARN]${NC}  $1"; }
log_error() { echo -e "${RED}[ERROR]${NC} $1"; }
log_step()  { echo -e "${CYAN}[STEP]${NC}  $1"; }

# 生成随机十六进制密钥（优先 openssl，回退 /dev/urandom + od）
generate_secret() {
    if command -v openssl >/dev/null 2>&1; then
        openssl rand -hex 32
    else
        od -An -N32 -tx1 /dev/urandom 2>/dev/null | tr -d ' \n'
    fi
}

# ---- 路径配置 ----
HOJ_ROOT="$(cd "$(dirname "$0")" && pwd)"
MYHOJ_DEPLOY_DIR="${MYHOJ_DEPLOY_DIR:-${HOJ_ROOT}/../myhoj-deploy}"
BACKEND_DIR="${HOJ_ROOT}/hoj-springboot"
FRONTEND_DIR="${HOJ_ROOT}/hoj-vue"
SCROLL_BOARD_DIR="${HOJ_ROOT}/hoj-scrollBoard"
SQL_DIR="${HOJ_ROOT}/sqlAndsetting"
# 备份目录：数据库全量备份 hoj_*.sql / hoj_*_mysql_*.zip，以及数据卷 hoj_*.tar.gz。
BACKUP_DIR="${HOJ_ROOT}/backup"

# 当前部署模式的 compose 子目录（standAlone=单机，distributed/main=分布式主部署机）。
# 向导选分布式时会覆盖为 distributed/main；各函数据此读对应 .env 与 docker-compose。
DEPLOY_ENV_DIR="${DEPLOY_ENV_DIR:-standAlone}"

# ---- Docker Compose 命令检测（优先 v2 的 docker compose 插件，兼容旧版 docker-compose）----
if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
    DOCKER_COMPOSE="docker compose"
elif command -v docker-compose >/dev/null 2>&1; then
    DOCKER_COMPOSE="docker-compose"
else
    log_error "未找到 Docker Compose（需要 docker compose 插件或 docker-compose 命令）"
    exit 1
fi

# ---- 可配置版本号 ----
BACKEND_JAR_NAME="${BACKEND_JAR_NAME:-hoj-backend-4.6.jar}"
JUDGE_SERVER_JAR_NAME="${JUDGE_SERVER_JAR_NAME:-hoj-judgeServer-4.6.jar}"
JUDGE_SERVER_CONTAINER_NAME="${JUDGE_SERVER_CONTAINER_NAME:-hoj-judgeserver}"

# =============================================================================
# 环境依赖检查（新机器首次构建前校验，给出友好安装提示）
# =============================================================================

check_environment() {
    local missing=0

    if command -v node >/dev/null 2>&1; then
        local node_major="$(node -p 'process.versions.node' 2>/dev/null | cut -d. -f1)"
        log_info "Node.js: $(node -v)"
        if [ -n "$node_major" ] && [ "$node_major" -lt 18 ] 2>/dev/null; then
            log_error "Node.js 版本过低（当前 $(node -v)），前端构建需要 18 或更高版本。"
            log_error "  请升级 Node.js 后重试。"
            missing=1
        fi
    else
        log_error "未找到 Node.js —— 前端构建需要它。"
        log_error "  安装方法（任选其一）："
        log_error "    • Ubuntu/Debian: sudo apt install -y nodejs npm"
        log_error "    • nvm: curl -o- https://raw.githubusercontent.com/nvm-sh/nvm/v0.39.7/install.sh | bash"
        log_error "    • 官网: https://nodejs.org （建议 18 或更高 LTS）"
        missing=1
    fi

    if command -v npm >/dev/null 2>&1; then
        log_info "npm: $(npm -v)"
    else
        log_error "未找到 npm —— 前端依赖安装需要它（通常随 Node.js 一起安装）。"
        missing=1
    fi

    if command -v mvn >/dev/null 2>&1; then
        log_info "Maven: $(mvn -v 2>/dev/null | head -1)"
    else
        log_error "未找到 Maven —— 后端 JAR 构建需要它。"
        log_error "  安装方法：sudo apt install -y maven （或 https://maven.apache.org/download.cgi）"
        missing=1
    fi

    if [ "$missing" -ne 0 ]; then
        echo ""
        log_error "检测到缺少上述依赖，无法继续构建。请先安装后再重试 './deploy.sh build'。"
        exit 1
    fi
}

# =============================================================================
# 构建函数
# =============================================================================

# pom.xml 要求 JDK 25（<release>25</release>）。系统默认 JDK 低于该版本时，
# 自动切换到本机已安装的 JDK 25（~/.jdks、/usr/lib/jvm 等常见位置），
# 避免非交互环境（CI/agent）里出现 "不支持发行版本 25" 的构建失败。
ensure_jdk25() {
    local required current candidate
    required="$(sed -n 's:.*<release>\([0-9][0-9]*\)</release>.*:\1:p' "${BACKEND_DIR}/pom.xml" 2>/dev/null | head -n 1)"
    [ -n "$required" ] || required=25
    if command -v java >/dev/null 2>&1; then
        current="$(java -version 2>&1 | sed -n 's/.*version "\([0-9][0-9]*\).*/\1/p' | head -n 1)"
    fi
    if [ -n "$current" ] && [ "$current" -ge "$required" ]; then
        return 0
    fi
    for candidate in "${HOME}/.jdks/jdk-${required}"* "/usr/lib/jvm/java-${required}"* "/usr/local/jdk-${required}"*; do
        if [ -x "${candidate}/bin/javac" ]; then
            export JAVA_HOME="${candidate}"
            export PATH="${JAVA_HOME}/bin:${PATH}"
            log_info "当前 JDK (${current:-未知}) 低于 pom 要求的 ${required}，已自动切换: JAVA_HOME=${JAVA_HOME}"
            return 0
        fi
    done
    log_warn "未找到 JDK ${required}，将使用当前 JDK 继续构建（可能失败），请安装后重试。"
}

build_backend() {
    log_step "构建后端 JAR..."
    ensure_jdk25
    cd "${BACKEND_DIR}"
    mvn package -DskipTests -q
    local jar_path="${BACKEND_DIR}/DataBackup/target/${BACKEND_JAR_NAME}"
    if [ ! -f "$jar_path" ]; then
        log_error "后端 JAR 构建失败: ${jar_path} 不存在"
        exit 1
    fi
    log_info "后端构建完成: ${jar_path}"
    cd "${HOJ_ROOT}"
}

build_frontend() {
    log_step "构建前端 dist..."
    cd "${FRONTEND_DIR}"

    if [ ! -f "package.json" ]; then
        log_error "未找到 ${FRONTEND_DIR}/package.json，前端目录不完整，无法构建。"
        exit 1
    fi

    # 前端依赖未安装（node_modules 缺失）时自动 npm install，避免报 vite: not found
    if [ ! -d "node_modules" ] || [ ! -x "node_modules/.bin/vite" ]; then
        log_warn "未检测到前端依赖（node_modules 缺失），这是新机器常见的报错 'vite: not found' 的根因。"
        log_info "正在安装前端依赖：npm install（首次安装可能需要几分钟，请耐心等待）..."
        if ! npm install; then
            echo ""
            log_error "前端依赖安装失败。请手动执行后重试："
            log_error "  cd ${FRONTEND_DIR}"
            log_error "  npm install"
            log_error "  （若网络受限，可改用国内镜像：npm install --registry=https://registry.npmmirror.com）"
            exit 1
        fi
        log_info "前端依赖安装完成。"
    fi

    npm run build
    if [ ! -d "${FRONTEND_DIR}/dist" ]; then
        log_error "前端构建失败: dist 目录不存在"
        exit 1
    fi
    log_info "前端构建完成: ${FRONTEND_DIR}/dist"
    cd "${HOJ_ROOT}"
}

# =============================================================================
# 初始化 myhoj-deploy 目录结构
# =============================================================================

init_deploy_dir() {
    local D="${MYHOJ_DEPLOY_DIR}"
    local force="${1:-}"

    # 如果已存在则先删除，但保护已有数据（hoj/ 为数据卷根，含 MySQL/Redis/testcase/判题文件）
    if [ -d "${D}" ]; then
        if [ "$force" != "--force" ] && [ -d "${D}/hoj" ] && [ -n "$(ls -A "${D}/hoj" 2>/dev/null)" ]; then
            log_error "检测到已有数据目录 ${D}/hoj（非空），拒绝删除以防误删数据库/判题数据。"
            log_error "  确认要清空并重新初始化，请运行: ./deploy.sh init --force"
            exit 1
        fi
        log_warn "myhoj-deploy 目录已存在，正在删除: ${D}"
        rm -rf "${D}"
    fi

    # 生成随机密钥（避免硬编码密码进入 .env；每次 init 重新生成）
    local GEN_REDIS_PW="${WIZ_REDIS_PW:-$(generate_secret)}"
    local GEN_MYSQL_PW="${WIZ_MYSQL_PW:-$(generate_secret)}"
    local GEN_NACOS_PW="${WIZ_NACOS_PW:-$(generate_secret)}"
    local GEN_JWT_SECRET="${WIZ_JWT_SECRET:-$(generate_secret)}"
    local GEN_JUDGE_TOKEN="${WIZ_JUDGE_TOKEN:-$(generate_secret)}"
    local GEN_RSYNC_PW="${WIZ_RSYNC_PW:-$(generate_secret)}"
    local AUTH_ENABLED=false
    [ "${WIZ_AUTH_MODE:-local}" = "casdoor" ] && AUTH_ENABLED=true

    log_step "初始化 myhoj-deploy 目录结构..."

    # 创建目录结构
    mkdir -p "${D}/standAlone"
    mkdir -p "${D}/src/backend"
    mkdir -p "${D}/src/frontend/html"
    mkdir -p "${D}/src/frontend/scrollBoard"
    mkdir -p "${D}/src/mysql"
    mkdir -p "${D}/src/mysql-checker/migrations"
    mkdir -p "${D}/src/rsync"
    mkdir -p "${D}/src/judgeserver"
    mkdir -p "${D}/distributed/main"
    mkdir -p "${D}/distributed/judgeserver"
    mkdir -p "${D}/hoj"

    # ---- src/backend/Dockerfile ----
    cat > "${D}/src/backend/Dockerfile" << 'DOCKERFILE_EOF'
FROM eclipse-temurin:25-jdk

# 装 curl：入口 check_nacos.sh 靠 curl 探测 nacos 就绪，temurin 基础镜像默认不带 curl
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

COPY *.jar /app.jar

COPY check_nacos.sh /check_nacos.sh

COPY run.sh /run.sh

ENV TZ=Asia/Shanghai

ENV BACKEND_SERVER_PORT=6688

VOLUME ["/hoj/file","/hoj/testcase"]

RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

CMD ["bash","/check_nacos.sh"]

EXPOSE $BACKEND_SERVER_PORT
DOCKERFILE_EOF

    # ---- src/backend/check_nacos.sh ----
    cat > "${D}/src/backend/check_nacos.sh" << 'EOF'
#!/bin/bash

while :
    do
        # 访问nacos注册中心，获取http状态码
        CODE=`curl -I -m 10 -o /dev/null -s -w %{http_code}  http://$NACOS_URL/nacos/index.html`
        # 判断状态码为200
        if [[ $CODE -eq 200 ]]; then
            # 输出绿色文字，并跳出循环
            echo -e "\033[42;34m nacos is ok \033[0m"
            break
        else
            # 暂停1秒
            sleep 1
        fi
    done

# while结束时，执行容器中的run.sh。
bash /run.sh
EOF

    # ---- src/backend/run.sh ----
    cat > "${D}/src/backend/run.sh" << 'EOF'
#!/bin/bash
if test -z "$JAVA_OPTS";then
	java -Djava.security.egd=file:/dev/./urandom -jar  /app.jar
else
	java $JAVA_OPTS -Djava.security.egd=file:/dev/./urandom -jar  /app.jar
fi
EOF

    # ---- src/frontend/Dockerfile ----
    cat > "${D}/src/frontend/Dockerfile" << 'DOCKERFILE_EOF'
FROM nginx:1.30-alpine

COPY default.conf.template /etc/nginx/conf.d/default.conf.template

COPY default.conf.ssl.template /etc/nginx/conf.d/default.conf.ssl.template

ADD html/ /usr/share/nginx/html/

ADD scrollBoard/ /usr/share/nginx/scrollBoard/

COPY ./run.sh /docker-entrypoint.sh

RUN chmod a+x /docker-entrypoint.sh

ENTRYPOINT ["/docker-entrypoint.sh"]

# 每次容器启动时执行
CMD ["nginx", "-g", "daemon off;"]

# 容器应用端口
EXPOSE 80

EXPOSE 443
DOCKERFILE_EOF

    # ---- src/frontend/run.sh ----
    cat > "${D}/src/frontend/run.sh" << 'EOF'
#!/usr/bin/env sh
set -eu
if [ "$USE_HTTPS" == "true" ]; then
	envsubst '${SERVER_NAME} ${BACKEND_SERVER_HOST} ${BACKEND_SERVER_PORT}' < /etc/nginx/conf.d/default.conf.ssl.template > /etc/nginx/conf.d/default.conf
else
	envsubst '${SERVER_NAME} ${BACKEND_SERVER_HOST} ${BACKEND_SERVER_PORT}' < /etc/nginx/conf.d/default.conf.template > /etc/nginx/conf.d/default.conf
fi
exec "$@"
EOF
    chmod +x "${D}/src/frontend/run.sh"

    # ---- src/frontend/default.conf.template ----
    cat > "${D}/src/frontend/default.conf.template" << 'EOF'
server {
	listen 80;
	server_name ${SERVER_NAME};
	root /usr/share/nginx/html;
    location /api{
		proxy_pass http://${BACKEND_SERVER_HOST}:${BACKEND_SERVER_PORT};
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
	    proxy_set_header   Host                 $http_host;
        proxy_set_header   X-Forwarded-Proto    $scheme;

        client_max_body_size 512M;
    }
    location ~ .*\.(js|json|css)$ {
            gzip on;
            gzip_static on;
            gzip_min_length 1k;
            gzip_http_version 1.1;
            gzip_comp_level 9;
            gzip_types  text/css application/javascript application/json;
            root /usr/share/nginx/html;
    }
    location / {
            index index.html;
            try_files $uri $uri/ /index.html;
    }
	location ^~ /scrollBoard{
        alias   /usr/share/nginx/scrollBoard;
        try_files $uri $uri/ /index.html;
        index index.html index.htm;
    }

}
EOF

    # ---- src/frontend/default.conf.ssl.template ----
    cat > "${D}/src/frontend/default.conf.ssl.template" << 'EOF'
server {
    listen 80;
    server_name ${SERVER_NAME};
    return 301 https://$host$request_uri;
}

server {
	listen 443 ssl;
	server_name ${SERVER_NAME};
    ssl_certificate /etc/nginx/etc/crt/server.crt;
    ssl_certificate_key /etc/nginx/etc/crt/server.key;
    ssl_session_timeout 5m;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_ciphers ECDHE-RSA-AES128-GCM-SHA256:HIGH:!aNULL:!MD5:!RC4:!DHE;
    ssl_prefer_server_ciphers on;

	root /usr/share/nginx/html;
    location /api{
		proxy_pass http://${BACKEND_SERVER_HOST}:${BACKEND_SERVER_PORT};
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
	    proxy_set_header   Host                 $http_host;
        proxy_set_header   X-Forwarded-Proto    $scheme;

        client_max_body_size 512M;
    }
    location ~ .*\.(js|json|css)$ {
            gzip on;
            gzip_static on;
            gzip_min_length 1k;
            gzip_http_version 1.1;
            gzip_comp_level 9;
            gzip_types  text/css application/javascript application/json;
            root /usr/share/nginx/html;
    }
    location / {
            index index.html;
            try_files $uri $uri/ /index.html;
    }
	location ^~ /scrollBoard{
        alias   /usr/share/nginx/scrollBoard;
        try_files $uri $uri/ /index.html;
        index index.html index.htm;
    }
}
EOF

    # ---- src/mysql/Dockerfile ----
    cat > "${D}/src/mysql/Dockerfile" << 'DOCKERFILE_EOF'
FROM mysql:8.0

ENV WORK_PATH=/usr/local/work
ENV AUTO_RUN_DIR=/docker-entrypoint-initdb.d
ENV FILE_0=hoj.sql
ENV FILE_1=nacos.sql
ENV FILE_2=nacos-data.sql
ENV INSTALL_DATA_SHELL=run.sh
ENV NACOS_DATA_SHELL=bcrypt
ENV NACOS_USERNAME=${NACOS_USERNAME}
ENV NACOS_PASSWORD=${NACOS_PASSWORD}

COPY ./$FILE_0 $WORK_PATH/
COPY ./$FILE_1 $WORK_PATH/
COPY ./$INSTALL_DATA_SHELL $AUTO_RUN_DIR/

ARG TARGETARCH
COPY ./bcrypt* $WORK_PATH/
RUN if [ "$TARGETARCH" = "arm64" ] || [ "$TARGETARCH" = "aarch64" ]; then \
        if [ -f "$WORK_PATH/bcrypt_arm" ]; then \
            mv $WORK_PATH/bcrypt_arm $WORK_PATH/bcrypt && rm -f $WORK_PATH/bcrypt_*; \
        fi \
    else \
        rm -f $WORK_PATH/bcrypt_arm; \
    fi

COPY ./mysql.cnf /etc/mysql/conf.d/

RUN chmod a+x $WORK_PATH/bcrypt

RUN echo '' > $WORK_PATH/$FILE_2

RUN chmod +777 $WORK_PATH/$FILE_2

RUN chmod a+x $AUTO_RUN_DIR/$INSTALL_DATA_SHELL
DOCKERFILE_EOF

    # ---- src/mysql/run.sh ----
    cat > "${D}/src/mysql/run.sh" << 'EOF'
#!/bin/bash

$WORK_PATH/bcrypt --username=$NACOS_USERNAME --password=$NACOS_PASSWORD --filepath=$WORK_PATH/$FILE_2;

sleep 2;

mysql -uroot -p$MYSQL_ROOT_PASSWORD << ENDSQL
system echo '================Start create database hoj====================';
source $WORK_PATH/$FILE_0;
system echo '================Start create database nacos==================';
source $WORK_PATH/$FILE_1;
system echo '================Start insert user into nacos=================';
source $WORK_PATH/$FILE_2;
system echo '=====================Everything is ok!=======================';
ENDSQL
EOF

    # ---- src/mysql/mysql.cnf ----
    cat > "${D}/src/mysql/mysql.cnf" << 'EOF'
[client]
default-character-set=utf8mb4

[mysql]
default-character-set=utf8mb4

[mysqld]
default_authentication_plugin=mysql_native_password
character-set-client-handshake=FALSE
character-set-server=utf8mb4
collation-server=utf8mb4_unicode_ci

innodb_buffer_pool_size=128M
innodb_log_file_size=64M
innodb_flush_method=O_DIRECT
innodb_flush_log_at_trx_commit=2

max_connections=200
max_connect_errors=1000
EOF

    # ---- src/mysql-checker/Dockerfile ----
    cat > "${D}/src/mysql-checker/Dockerfile" << 'DOCKERFILE_EOF'
# 原 arey/mysql-client 仅发布 latest 无版本标签且久未维护，改用官方 mysql:8.0
#（自带 mysql 客户端；本镜像仅用其客户端执行迁移，ENTRYPOINT 已覆盖不会启动 mysqld）
FROM mysql:8.0

COPY ./migrations/ /sql/migrations/

COPY ./update.sh /sql/

ENTRYPOINT ["/bin/sh", "/sql/update.sh"]
DOCKERFILE_EOF

    # ---- src/mysql-checker/update.sh ----
    cat > "${D}/src/mysql-checker/update.sh" << 'EOF'
#!/bin/sh
# 数据库表结构迁移：只改表结构（幂等 DDL），不碰数据

# 等待 MySQL 就绪
while ! mysql -h mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "select 1;" >/dev/null 2>&1; do
  sleep 3
done

# 依次应用表结构迁移脚本（均幂等：CREATE TABLE IF NOT EXISTS / ALTER TABLE ADD COLUMN）
for f in /sql/migrations/*.sql; do
  echo "[migration] applying: $f"
  mysql -h mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -D hoj -e "source $f"
done

echo '[migration] done'
EOF

    # ---- src/rsync/Dockerfile ----
    cat > "${D}/src/rsync/Dockerfile" << 'DOCKERFILE_EOF'
FROM ubuntu:18.04

RUN apt-get update && apt-get -y install rsync

RUN mkdir -p /hoj/rsyncd

COPY run.sh /hoj/rsyncd/run.sh

COPY rsyncd.conf /hoj/rsyncd/rsyncd.conf

CMD /bin/bash /hoj/rsyncd/run.sh && tail -f /dev/null
DOCKERFILE_EOF

    # ---- src/rsync/rsyncd.conf ----
    cat > "${D}/src/rsync/rsyncd.conf" << 'EOF'
port = 873
uid = root
gid = root
use chroot = yes
read only = yes
log file = /hoj/log/rsyncd.log
[testcase]
path = /hoj/testcase/
list = yes
auth users = hojrsync
secrets file = /hoj/rsyncd/rsyncd_master.passwd
EOF

    # ---- src/rsync/run.sh ----
    cat > "${D}/src/rsync/run.sh" << 'EOF'
#!/usr/bin/bash
if [ "$RSYNC_MODE" == "master" ]; then
	echo "$RSYNC_USER:$RSYNC_PASSWORD" > /hoj/rsyncd/rsyncd_master.passwd
	chmod 600 /hoj/rsyncd/rsyncd_master.passwd
	rsync --daemon --config=/hoj/rsyncd/rsyncd.conf
else
	echo "$RSYNC_PASSWORD" > /hoj/rsyncd/rsyncd_slave.passwd
	chmod 600 /hoj/rsyncd/rsyncd_slave.passwd
	while true
	do
		rsync -avz --delete --progress --password-file=/hoj/rsyncd/rsyncd_slave.passwd $RSYNC_USER@$RSYNC_MASTER_ADDR::testcase /hoj/testcase >> /hoj/log/rsync_slave.log
		sleep 100
	done
fi
EOF

    # ---- src/judgeserver/Dockerfile ----
    cat > "${D}/src/judgeserver/Dockerfile" << 'DOCKERFILE_EOF'
# 基于远程 judgeserver 镜像（含各语言编译环境 + Sandbox + check_nacos.sh/run.sh 等），
# 额外装入 Java 25 仅用于启动 Boot 4 判题主程序，并覆盖进本地构建的 app.jar。
# 注意：判题沙箱编译/运行提交代码走 language.yml 里的绝对路径（/usr/bin/gcc、/usr/bin/java 等），
# 仍使用原镜像的 Java 8 等工具链，故这里不动 PATH，只在 run.sh 里显式用新 JDK 启动主程序。
FROM eclipse-temurin:25-jdk AS jdk

FROM registry.cn-shenzhen.aliyuncs.com/hcode/hoj_judgeserver

COPY --from=jdk /opt/java/openjdk /opt/java/openjdk

COPY run.sh /judge/server/run.sh

COPY app.jar /judge/server/app.jar
DOCKERFILE_EOF

    # ---- src/judgeserver/run.sh ----
    # 在远程镜像原 run.sh 基础上，仅把主程序 java 改为 Java 25（/opt/java/openjdk/bin/java），
    # 其余（ulimit、Sandbox 启动、JAVA_OPTS 分支）保持不变。
    cat > "${D}/src/judgeserver/run.sh" << 'RUNSH_EOF'
#!/bin/bash
ulimit -s unlimited

chmod +777 Sandbox-amd64
chmod +777 Sandbox-arm64

get_arch=`arch`

file="Sandbox-amd64"

if [[ $get_arch =~ "x86_64" ]];then
    file="Sandbox-amd64"
elif [[ $get_arch =~ "aarch64" ]];then
    file="Sandbox-arm64"
else
    file="Sandbox-amd64"
    echo "!!!Warning: the security sandbox [go-judge] of judgeserver only supports the linux systems of amd64 and arm64, but the current system architecture is $get_arch."
    echo "!!!Warning: So now the amd64 version is used by default, and may cause the security sandbox [go-judge] to fail to start normally!"
fi

# 主程序运行所需 Java 17+（Boot 4）；判题沙箱编译/运行提交代码仍走 /usr/bin 下的 Java 8 绝对路径
JAVA_BIN="${JAVA_BIN:-/opt/java/openjdk/bin/java}"

if test -z "$PARALLEL_TASK";then
	nohup ./$file --silent=true --file-timeout=5m &
	echo -e "\033[42;34m ./$file --silent=true --file-timeout=5m \033[0m"
elif [ -z "$(echo $PARALLEL_TASK | sed 's#[0-9]##g')" ]; then
	nohup ./$file --silent=true --file-timeout=5m --parallelism=$PARALLEL_TASK &
	echo -e "\033[42;34m ./$file --silent=true --file-timeout=5m --parallelism=$PARALLEL_TASK \033[0m"
else
	nohup ./$file --silent=true --file-timeout=5m &
	echo -e "\033[42;34m ./$file --silent=true --file-timeout=5m \033[0m"
fi

if test -z "$JAVA_OPTS";then
	$JAVA_BIN -XX:+UseG1GC -Djava.security.egd=file:/dev/./urandom -jar ./app.jar
else
	$JAVA_BIN -XX:+UseG1GC $JAVA_OPTS -Djava.security.egd=file:/dev/./urandom -jar ./app.jar
fi
RUNSH_EOF

    # ---- standAlone/.env ----
    cat > "${D}/standAlone/.env" << EOF
# hoj全部数据存储的文件夹位置（默认当前路径生成hoj文件夹）
HOJ_DATA_DIRECTORY=../hoj

# redis的配置
REDIS_HOST=172.20.0.2
REDIS_PORT=${WIZ_REDIS_PORT:-6380}
REDIS_PASSWORD=${GEN_REDIS_PW}

# mysql的docker内网ip
MYSQL_HOST=172.20.0.3
# mysql暴露的端口号
MYSQL_PUBLIC_PORT=${WIZ_MYSQL_PUBLIC_PORT:-3391}
# mysql的密码
MYSQL_ROOT_PASSWORD=${GEN_MYSQL_PW}
# 如果判题服务是分布式，请提供当前mysql所在服务器的公网ip
MYSQL_PUBLIC_HOST=172.20.0.3

# nacos的配置
NACOS_HOST=172.20.0.4
NACOS_PORT=${WIZ_NACOS_PORT:-8849}
NACOS_USERNAME=root
NACOS_PASSWORD=${GEN_NACOS_PW}

# frontend前端服务的配置
FRONTEND_PORT=${WIZ_FRONTEND_PORT:-8003}

# backend后端服务的配置
BACKEND_HOST=172.20.0.5
BACKEND_PORT=${WIZ_BACKEND_PORT:-6688}
# token加密秘钥 默认则生成32位随机密钥
JWT_TOKEN_SECRET=${GEN_JWT_SECRET}
# token过期时间默认为24小时 86400s
JWT_TOKEN_EXPIRE=86400
# token默认12小时可自动刷新
JWT_TOKEN_FRESH_EXPIRE=43200
# 登录方式：false=OJ 原生登录，true=外部 Casdoor 统一认证
CASDOOR_ENABLED=${AUTH_ENABLED}
CASDOOR_ENDPOINT=${WIZ_CASDOOR_ENDPOINT:-http://localhost:8000}
CASDOOR_ISSUER=${WIZ_CASDOOR_ISSUER:-http://localhost:8000}
CASDOOR_CLIENT_ID=${WIZ_CASDOOR_CLIENT_ID:-}
CASDOOR_CLIENT_SECRET=${WIZ_CASDOOR_CLIENT_SECRET:-}
CASDOOR_ORGANIZATION=${WIZ_CASDOOR_ORGANIZATION:-broj}
CASDOOR_APPLICATION=${WIZ_CASDOOR_APPLICATION:-broj}
CASDOOR_REDIRECT_URI=${WIZ_CASDOOR_REDIRECT_URI:-http://localhost:${WIZ_FRONTEND_PORT:-8003}/auth/callback}
CASDOOR_DOGTI_REDIRECT_URI=${WIZ_CASDOOR_DOGTI_REDIRECT_URI:-http://localhost:8070/auth/callback}
CASDOOR_AUTO_PROVISION=${WIZ_CASDOOR_AUTO_PROVISION:-false}
CASDOOR_ALLOW_INSECURE_ENDPOINT=${WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT:-false}
# 调用判题服务器的token 默认则生成32位随机密钥
JUDGE_TOKEN=${GEN_JUDGE_TOKEN}
# 请使用邮件服务的域名或ip
EMAIL_SERVER_HOST=smtp.qq.com
EMAIL_SERVER_PORT=465
EMAIL_USERNAME=your_email_username
EMAIL_PASSWORD=your_email_password
# 开启虚拟判题请提供对应oj的账号密码 格式为
# username1,username2,...
# password1,password2,...
HDU_ACCOUNT_USERNAME_LIST=
HDU_ACCOUNT_PASSWORD_LIST=
CF_ACCOUNT_USERNAME_LIST=
CF_ACCOUNT_PASSWORD_LIST=
POJ_ACCOUNT_USERNAME_LIST=
POJ_ACCOUNT_PASSWORD_LIST=
ATCODER_ACCOUNT_USERNAME_LIST=
ATCODER_ACCOUNT_PASSWORD_LIST=
SPOJ_ACCOUNT_USERNAME_LIST=
SPOJ_ACCOUNT_PASSWORD_LIST=
LIBRE_ACCOUNT_USERNAME_LIST=
LIBRE_ACCOUNT_PASSWORD_LIST=
# 是否强制使用上面配置的账号覆盖系统原有的账号列表
FORCED_UPDATE_REMOTE_JUDGE_ACCOUNT=false

# judgeserver的配置
JUDGE_SERVER_IP=172.20.0.7
JUDGE_SERVER_PORT=${WIZ_JUDGE_SERVER_PORT:-8088}
JUDGE_SERVER_NAME=judger-alone
# -1表示可接收最大判题任务数为cpu核心数+1
MAX_TASK_NUM=-1
# 当前判题服务器是否开启远程虚拟判题功能
REMOTE_JUDGE_OPEN=true
# -1表示可接收最大远程判题任务数为cpu核心数*2+1
REMOTE_JUDGE_MAX_TASK_NUM=-1
# 默认沙盒并行判题程序数为cpu核心数
PARALLEL_TASK=default

# 微信小程序配置（appid/secret/订阅模板id，上线前填真实值）
WECHAT_APPID=
WECHAT_SECRET=
WECHAT_TMPL_PUBLISH=
WECHAT_TMPL_DONE=

# docker network的配置
SUBNET=172.20.0.0/16
EOF

    # ---- standAlone/docker-compose.yml ----
    cat > "${D}/standAlone/docker-compose.yml" << 'DOCKERCOMPOSE_EOF'
services:
  hoj-redis:
    image: redis:7-alpine
    container_name: hoj-redis
    restart: always
    volumes:
      - ${HOJ_DATA_DIRECTORY}/data/redis/data:/data
    networks:
      hoj-network:
        ipv4_address: ${REDIS_HOST:-172.20.0.2}
    ports:
      - ${REDIS_PORT:-6379}:6379
    command: redis-server --requirepass ${REDIS_PASSWORD:-hoj123456} --appendonly yes
    healthcheck:
      test: ["CMD", "redis-cli", "-a", "${REDIS_PASSWORD:-hoj123456}", "ping"]
      interval: 10s
      timeout: 10s
      retries: 10

  hoj-mysql:
    image: registry.cn-shenzhen.aliyuncs.com/hcode/hoj_database
    container_name: hoj-mysql
    restart: always
    volumes:
      - ${HOJ_DATA_DIRECTORY}/data/mysql/data:/var/lib/mysql
    environment:
      - MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      # 供 healthcheck 使用，避免密码以 -p 明文出现在进程命令行
      - MYSQL_PWD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      - TZ=Asia/Shanghai
      - NACOS_USERNAME=${NACOS_USERNAME:-root}
      - NACOS_PASSWORD=${NACOS_PASSWORD:-hoj123456}
    ports:
      - ${MYSQL_PUBLIC_PORT:-3306}:3306
    networks:
      hoj-network:
        ipv4_address: ${MYSQL_HOST:-172.20.0.3}
    healthcheck:
      test: ["CMD", "mysqladmin", "ping", "-h", "localhost", "-u", "root", "--silent"]
      interval: 10s
      timeout: 10s
      retries: 10

  hoj-nacos:
    image: nacos/nacos-server:v2.4.3
    container_name: hoj-nacos
    restart: always
    depends_on:
      hoj-mysql:
        condition: service_healthy
    environment:
      - JVM_XMX=384m
      - JVM_XMS=384m
      - JVM_XMN=192m
      - MODE=standalone
      - SPRING_DATASOURCE_PLATFORM=mysql
      - MYSQL_SERVICE_HOST=${MYSQL_HOST:-172.20.0.3}
      - MYSQL_SERVICE_PORT=3306
      - MYSQL_SERVICE_USER=root
      - MYSQL_SERVICE_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      - MYSQL_SERVICE_DB_NAME=nacos
      - NACOS_AUTH_ENABLE=true
      # Nacos 2.x 开启鉴权后改用 JWT，必须提供 >=256bit 的 base64 密钥，否则报
      # "The specified key byte array is 0 bits ... HMAC-SHA" 而启动失败
      - NACOS_AUTH_TOKEN=${NACOS_AUTH_TOKEN:-mpKio7W8FhYYYSHBmTSfYhyTO/AVbFSpHQeVO0acuX+MM0/rxAaUxACp5RpFJ4Kf}
      # 2.4.3 鉴权还需配置服务端身份 key/value，否则所有请求(含健康检查) 403
      # "Invalid server identity key or value"
      - NACOS_AUTH_IDENTITY_KEY=${NACOS_AUTH_IDENTITY_KEY:-serverIdentity}
      - NACOS_AUTH_IDENTITY_VALUE=${NACOS_AUTH_IDENTITY_VALUE:-security}
    ports:
      - ${NACOS_PORT:-8848}:8848
      - ${NACOS_GRPC_PORT:-9848}:9848
      - ${NACOS_GRPC_SERVER_PORT:-9849}:9849
    healthcheck:
      test: ["CMD", "curl", "-f", "-H", "serverIdentity: security", "http://${NACOS_HOST:-172.20.0.4}:8848/nacos/v1/console/health/readiness"]
      interval: 10s
      timeout: 10s
      retries: 12
    networks:
      hoj-network:
        ipv4_address: ${NACOS_HOST:-172.20.0.4}

  hoj-backend:
    build:
      context: ../src/backend
      dockerfile: Dockerfile
    image: myhoj/backend:v2
    container_name: hoj-backend
    restart: always
    depends_on:
      hoj-redis:
        condition: service_healthy
      hoj-mysql:
        condition: service_healthy
      hoj-nacos:
        condition: service_started
    volumes:
      - ${HOJ_DATA_DIRECTORY}/file:/hoj/file
      - ${HOJ_DATA_DIRECTORY}/testcase:/hoj/testcase
      - ${HOJ_DATA_DIRECTORY}/log/backend:/hoj/log/backend
    environment:
      - TZ=Asia/Shanghai
      - JAVA_OPTS=-Xms192m -Xmx384m
      - BACKEND_SERVER_PORT=${BACKEND_PORT:-6688}
      - NACOS_URL=${NACOS_HOST:-172.20.0.4}:8848
      - NACOS_USERNAME=${NACOS_USERNAME:-root}
      - NACOS_PASSWORD=${NACOS_PASSWORD:-hoj123456}
      - JWT_TOKEN_SECRET=${JWT_TOKEN_SECRET:-default}
      - JWT_TOKEN_EXPIRE=${JWT_TOKEN_EXPIRE:-86400}
      - JWT_TOKEN_FRESH_EXPIRE=${JWT_TOKEN_FRESH_EXPIRE:-43200}
      - CASDOOR_ENABLED=${CASDOOR_ENABLED:-false}
      - CASDOOR_ENDPOINT=${CASDOOR_ENDPOINT:-http://localhost:8000}
      - CASDOOR_ISSUER=${CASDOOR_ISSUER:-http://localhost:8000}
      - CASDOOR_CLIENT_ID=${CASDOOR_CLIENT_ID:-}
      - CASDOOR_CLIENT_SECRET=${CASDOOR_CLIENT_SECRET:-}
      - CASDOOR_ORGANIZATION=${CASDOOR_ORGANIZATION:-broj}
      - CASDOOR_APPLICATION=${CASDOOR_APPLICATION:-broj}
      - CASDOOR_REDIRECT_URI=${CASDOOR_REDIRECT_URI:-http://localhost:8003/auth/callback}
      - CASDOOR_DOGTI_REDIRECT_URI=${CASDOOR_DOGTI_REDIRECT_URI:-http://localhost:8070/auth/callback}
      - CASDOOR_AUTO_PROVISION=${CASDOOR_AUTO_PROVISION:-false}
      - CASDOOR_ALLOW_INSECURE_ENDPOINT=${CASDOOR_ALLOW_INSECURE_ENDPOINT:-false}
      - JUDGE_TOKEN=${JUDGE_TOKEN:-default}
      - MYSQL_HOST=${MYSQL_HOST:-172.20.0.3}
      - MYSQL_PUBLIC_HOST=${MYSQL_PUBLIC_HOST}
      - MYSQL_PUBLIC_PORT=${MYSQL_PUBLIC_PORT:-3306}
      - MYSQL_PORT=3306
      - MYSQL_DATABASE_NAME=hoj
      - MYSQL_USERNAME=root
      - MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      - EMAIL_SERVER_HOST=${EMAIL_SERVER_HOST:-smtp.qq.com}
      - EMAIL_SERVER_PORT=${EMAIL_SERVER_PORT:-465}
      - EMAIL_USERNAME=${EMAIL_USERNAME:-your_email_username}
      - EMAIL_PASSWORD=${EMAIL_PASSWORD:-your_email_password}
      - REDIS_HOST=${REDIS_HOST:-172.20.0.2}
      - REDIS_PORT=6379
      - REDIS_PASSWORD=${REDIS_PASSWORD:-hoj123456}
      - OPEN_REMOTE_JUDGE=true
      - HDU_ACCOUNT_USERNAME_LIST=${HDU_ACCOUNT_USERNAME_LIST}
      - HDU_ACCOUNT_PASSWORD_LIST=${HDU_ACCOUNT_PASSWORD_LIST}
      - CF_ACCOUNT_USERNAME_LIST=${CF_ACCOUNT_USERNAME_LIST}
      - CF_ACCOUNT_PASSWORD_LIST=${CF_ACCOUNT_PASSWORD_LIST}
      - POJ_ACCOUNT_USERNAME_LIST=${POJ_ACCOUNT_USERNAME_LIST}
      - POJ_ACCOUNT_PASSWORD_LIST=${POJ_ACCOUNT_PASSWORD_LIST}
      - ATCODER_ACCOUNT_USERNAME_LIST=${ATCODER_ACCOUNT_USERNAME_LIST}
      - ATCODER_ACCOUNT_PASSWORD_LIST=${ATCODER_ACCOUNT_PASSWORD_LIST}
      - SPOJ_ACCOUNT_USERNAME_LIST=${SPOJ_ACCOUNT_USERNAME_LIST}
      - SPOJ_ACCOUNT_PASSWORD_LIST=${SPOJ_ACCOUNT_PASSWORD_LIST}
      - LIBRE_ACCOUNT_USERNAME_LIST=${LIBRE_ACCOUNT_USERNAME_LIST}
      - LIBRE_ACCOUNT_PASSWORD_LIST=${LIBRE_ACCOUNT_PASSWORD_LIST}
      - FORCED_UPDATE_REMOTE_JUDGE_ACCOUNT=${FORCED_UPDATE_REMOTE_JUDGE_ACCOUNT:-false}
      - WECHAT_APPID=${WECHAT_APPID:-}
      - WECHAT_SECRET=${WECHAT_SECRET:-}
      - WECHAT_TMPL_PUBLISH=${WECHAT_TMPL_PUBLISH:-}
      - WECHAT_TMPL_DONE=${WECHAT_TMPL_DONE:-}
    ports:
      - ${BACKEND_PORT:-6688}:${BACKEND_PORT:-6688}
    networks:
      hoj-network:
        ipv4_address: ${BACKEND_HOST:-172.20.0.5}

  hoj-frontend:
    build:
      context: ../src/frontend
      dockerfile: Dockerfile
    image: myhoj/frontend:v2
    container_name: hoj-frontend
    restart: always
    environment:
      - SERVER_NAME=localhost
      - BACKEND_SERVER_HOST=${BACKEND_HOST:-172.20.0.5}
      - BACKEND_SERVER_PORT=${BACKEND_PORT:-6688}
      - USE_HTTPS=false
    ports:
      - "${FRONTEND_PORT:-8003}:80"
      - "4431:443"
    networks:
      hoj-network:
        ipv4_address: 172.20.0.6

  hoj-judgeserver:
    build:
      context: ../src/judgeserver
      dockerfile: Dockerfile
    image: myhoj/judgeserver:v2
    container_name: hoj-judgeserver
    restart: always
    depends_on:
      hoj-mysql:
        condition: service_healthy
      hoj-nacos:
        condition: service_healthy
    volumes:
      - ${HOJ_DATA_DIRECTORY}/testcase:/judge/test_case
      - ${HOJ_DATA_DIRECTORY}/judge/log:/judge/log
      - ${HOJ_DATA_DIRECTORY}/judge/run:/judge/run
      - ${HOJ_DATA_DIRECTORY}/judge/spj:/judge/spj
      - ${HOJ_DATA_DIRECTORY}/judge/interactive:/judge/interactive
      - ${HOJ_DATA_DIRECTORY}/log/judgeserver:/judge/log/judgeserver
    environment:
      - TZ=Asia/Shanghai
      - JAVA_OPTS=-Xms192m -Xmx384m
      - JUDGE_SERVER_IP=${JUDGE_SERVER_IP:-172.20.0.7}
      - JUDGE_SERVER_PORT=${JUDGE_SERVER_PORT:-8088}
      - JUDGE_SERVER_NAME=${JUDGE_SERVER_NAME:-judger-alone}
      - NACOS_URL=${NACOS_HOST:-172.20.0.4}:8848
      - NACOS_USERNAME=${NACOS_USERNAME:-root}
      - NACOS_PASSWORD=${NACOS_PASSWORD:-hoj123456}
      - MAX_TASK_NUM=${MAX_TASK_NUM:--1}
      - REMOTE_JUDGE_OPEN=${REMOTE_JUDGE_OPEN:-true}
      - REMOTE_JUDGE_MAX_TASK_NUM=${REMOTE_JUDGE_MAX_TASK_NUM:--1}
      - PARALLEL_TASK=${PARALLEL_TASK:-default}
      - WECHAT_APPID=${WECHAT_APPID:-}
      - WECHAT_SECRET=${WECHAT_SECRET:-}
      - WECHAT_TMPL_PUBLISH=${WECHAT_TMPL_PUBLISH:-}
      - WECHAT_TMPL_DONE=${WECHAT_TMPL_DONE:-}
    ports:
      - ${JUDGE_SERVER_PORT:-8088}:${JUDGE_SERVER_PORT:-8088}
    healthcheck:
      test: curl -f http://${JUDGE_SERVER_IP:-172.20.0.7}:${JUDGE_SERVER_PORT:-8088}/version || exit 1
      interval: 30s
      timeout: 10s
      retries: 3
    privileged: true
    shm_size: 512mb
    networks:
      hoj-network:
        ipv4_address: 172.20.0.7

  hoj-mysql-checker:
    build:
      context: ../src/mysql-checker
      dockerfile: Dockerfile
    image: myhoj/mysql-checker:v2
    container_name: hoj-mysql-checker
    depends_on:
      hoj-mysql:
        condition: service_healthy
    links:
      - hoj-mysql:mysql
    environment:
      - MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
    networks:
      hoj-network:
        ipv4_address: 172.20.0.8

  hoj-autohealth:
    restart: always
    container_name: hoj-autohealth
    image: willfarrell/autoheal
    environment:
      - AUTOHEAL_CONTAINER_LABEL=all
    volumes:
      - /var/run/docker.sock:/var/run/docker.sock

networks:
  hoj-network:
    driver: bridge
    ipam:
      config:
        - subnet: ${SUBNET:-172.20.0.0/16}
DOCKERCOMPOSE_EOF

    # ---- distributed/main/docker-compose.yml ----
    cat > "${D}/distributed/main/docker-compose.yml" << 'DOCKERCOMPOSE_EOF'
services:

  hoj-redis:
    image: redis:7-alpine
    container_name: hoj-redis
    restart: always
    volumes:
      - ${HOJ_DATA_DIRECTORY}/data/redis/data:/data
    networks:
      hoj-network:
        ipv4_address: ${REDIS_HOST:-172.20.0.2}
    ports:
      - ${REDIS_PORT:-6379}:6379
    command: redis-server --requirepass ${REDIS_PASSWORD:-hoj123456} --appendonly yes

  hoj-mysql:
    image: registry.cn-shenzhen.aliyuncs.com/hcode/hoj_database
    container_name: hoj-mysql
    restart: always
    volumes:
      - ${HOJ_DATA_DIRECTORY}/data/mysql/data:/var/lib/mysql
    environment:
      - MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      # 供 healthcheck 使用，避免密码以 -p 明文出现在进程命令行
      - MYSQL_PWD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      - TZ=Asia/Shanghai
      - NACOS_USERNAME=${NACOS_USERNAME:-root}
      - NACOS_PASSWORD=${NACOS_PASSWORD:-hoj123456}
    ports:
      - ${MYSQL_PUBLIC_PORT:-3306}:3306
    networks:
      hoj-network:
        ipv4_address: ${MYSQL_HOST:-172.20.0.3}

  hoj-nacos:
    image: nacos/nacos-server:v2.4.3
    container_name: hoj-nacos
    restart: always
    depends_on:
      - hoj-mysql
    environment:
      - JVM_XMX=384m
      - JVM_XMS=384m
      - JVM_XMN=192m
      - MODE=standalone
      - SPRING_DATASOURCE_PLATFORM=mysql
      - MYSQL_SERVICE_HOST=${MYSQL_HOST:-172.20.0.3}
      - MYSQL_SERVICE_PORT=3306
      - MYSQL_SERVICE_USER=root
      - MYSQL_SERVICE_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      - MYSQL_SERVICE_DB_NAME=nacos
      - NACOS_AUTH_ENABLE=true
      # Nacos 2.x 开启鉴权后改用 JWT，必须提供 >=256bit 的 base64 密钥，否则报
      # "The specified key byte array is 0 bits ... HMAC-SHA" 而启动失败
      - NACOS_AUTH_TOKEN=${NACOS_AUTH_TOKEN:-mpKio7W8FhYYYSHBmTSfYhyTO/AVbFSpHQeVO0acuX+MM0/rxAaUxACp5RpFJ4Kf}
      # 2.4.3 鉴权还需配置服务端身份 key/value，否则所有请求(含健康检查) 403
      # "Invalid server identity key or value"
      - NACOS_AUTH_IDENTITY_KEY=${NACOS_AUTH_IDENTITY_KEY:-serverIdentity}
      - NACOS_AUTH_IDENTITY_VALUE=${NACOS_AUTH_IDENTITY_VALUE:-security}
    ports:
      - ${NACOS_PORT:-8848}:8848
      - ${NACOS_GRPC_PORT:-9848}:9848
      - ${NACOS_GRPC_SERVER_PORT:-9849}:9849
    healthcheck:
      test: ["CMD", "curl", "-f", "-H", "serverIdentity: security", "http://${NACOS_HOST:-172.20.0.4}:8848/nacos/v1/console/health/readiness"]
      interval: 6s
      timeout: 10s
      retries: 10
    networks:
      hoj-network:
        ipv4_address: ${NACOS_HOST:-172.20.0.4}

  hoj-backend:
    build:
      context: ../../src/backend
      dockerfile: Dockerfile
    image: myhoj/backend:v2
    container_name: hoj-backend
    restart: always
    depends_on:
      - hoj-redis
      - hoj-mysql
      - hoj-nacos
    volumes:
      - ${HOJ_DATA_DIRECTORY}/file:/hoj/file
      - ${HOJ_DATA_DIRECTORY}/testcase:/hoj/testcase
      - ${HOJ_DATA_DIRECTORY}/log/backend:/hoj/log/backend
    environment:
      - TZ=Asia/Shanghai
      - BACKEND_SERVER_PORT=${BACKEND_PORT:-6688}
      - NACOS_URL=${NACOS_HOST:-172.20.0.4}:8848
      - NACOS_USERNAME=${NACOS_USERNAME:-root}
      - NACOS_PASSWORD=${NACOS_PASSWORD:-hoj123456}
      - JWT_TOKEN_SECRET=${JWT_TOKEN_SECRET:-default}
      - JWT_TOKEN_EXPIRE=${JWT_TOKEN_EXPIRE:-86400}
      - JWT_TOKEN_FRESH_EXPIRE=${JWT_TOKEN_FRESH_EXPIRE:-43200}
      - CASDOOR_ENABLED=${CASDOOR_ENABLED:-false}
      - CASDOOR_ENDPOINT=${CASDOOR_ENDPOINT:-http://localhost:8000}
      - CASDOOR_ISSUER=${CASDOOR_ISSUER:-http://localhost:8000}
      - CASDOOR_CLIENT_ID=${CASDOOR_CLIENT_ID:-}
      - CASDOOR_CLIENT_SECRET=${CASDOOR_CLIENT_SECRET:-}
      - CASDOOR_ORGANIZATION=${CASDOOR_ORGANIZATION:-broj}
      - CASDOOR_APPLICATION=${CASDOOR_APPLICATION:-broj}
      - CASDOOR_REDIRECT_URI=${CASDOOR_REDIRECT_URI:-http://localhost:8004/auth/callback}
      - CASDOOR_DOGTI_REDIRECT_URI=${CASDOOR_DOGTI_REDIRECT_URI:-http://localhost:8070/auth/callback}
      - CASDOOR_AUTO_PROVISION=${CASDOOR_AUTO_PROVISION:-false}
      - CASDOOR_ALLOW_INSECURE_ENDPOINT=${CASDOOR_ALLOW_INSECURE_ENDPOINT:-false}
      - JUDGE_TOKEN=${JUDGE_TOKEN:-default}
      - MYSQL_HOST=${MYSQL_HOST:-172.20.0.3}
      - MYSQL_PUBLIC_HOST=${MYSQL_PUBLIC_HOST:-172.20.0.3}
      - MYSQL_PUBLIC_PORT=${MYSQL_PUBLIC_PORT:-3306}
      - MYSQL_PORT=3306
      - MYSQL_DATABASE_NAME=hoj
      - MYSQL_USERNAME=root
      - MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
      - EMAIL_SERVER_HOST=${EMAIL_SERVER_HOST:-smtp.qq.com}
      - EMAIL_SERVER_PORT=${EMAIL_SERVER_PORT:-465}
      - EMAIL_USERNAME=${EMAIL_USERNAME:-your_email_username}
      - EMAIL_PASSWORD=${EMAIL_PASSWORD:-your_email_password}
      - REDIS_HOST=${REDIS_HOST:-172.20.0.2}
      - REDIS_PORT=6379
      - REDIS_PASSWORD=${REDIS_PASSWORD:-hoj123456}
      - OPEN_REMOTE_JUDGE=true
      - HDU_ACCOUNT_USERNAME_LIST=${HDU_ACCOUNT_USERNAME_LIST}
      - HDU_ACCOUNT_PASSWORD_LIST=${HDU_ACCOUNT_PASSWORD_LIST}
      - CF_ACCOUNT_USERNAME_LIST=${CF_ACCOUNT_USERNAME_LIST}
      - CF_ACCOUNT_PASSWORD_LIST=${CF_ACCOUNT_PASSWORD_LIST}
      - POJ_ACCOUNT_USERNAME_LIST=${POJ_ACCOUNT_USERNAME_LIST}
      - POJ_ACCOUNT_PASSWORD_LIST=${POJ_ACCOUNT_PASSWORD_LIST}
      - ATCODER_ACCOUNT_USERNAME_LIST=${ATCODER_ACCOUNT_USERNAME_LIST}
      - ATCODER_ACCOUNT_PASSWORD_LIST=${ATCODER_ACCOUNT_PASSWORD_LIST}
      - SPOJ_ACCOUNT_USERNAME_LIST=${SPOJ_ACCOUNT_USERNAME_LIST}
      - SPOJ_ACCOUNT_PASSWORD_LIST=${SPOJ_ACCOUNT_PASSWORD_LIST}
      - LIBRE_ACCOUNT_USERNAME_LIST=${LIBRE_ACCOUNT_USERNAME_LIST}
      - LIBRE_ACCOUNT_PASSWORD_LIST=${LIBRE_ACCOUNT_PASSWORD_LIST}
      - FORCED_UPDATE_REMOTE_JUDGE_ACCOUNT=${FORCED_UPDATE_REMOTE_JUDGE_ACCOUNT:-false}
      - WECHAT_APPID=${WECHAT_APPID:-}
      - WECHAT_SECRET=${WECHAT_SECRET:-}
      - WECHAT_TMPL_PUBLISH=${WECHAT_TMPL_PUBLISH:-}
      - WECHAT_TMPL_DONE=${WECHAT_TMPL_DONE:-}
    ports:
      - ${BACKEND_PORT:-6688}:${BACKEND_PORT:-6688}
    networks:
      hoj-network:
        ipv4_address: ${BACKEND_HOST:-172.20.0.5}

  hoj-frontend:
    build:
      context: ../../src/frontend
      dockerfile: Dockerfile
    image: myhoj/frontend:v2
    container_name: hoj-frontend
    restart: always
    environment:
      - SERVER_NAME=localhost
      - BACKEND_SERVER_HOST=${BACKEND_HOST:-172.20.0.5}
      - BACKEND_SERVER_PORT=${BACKEND_PORT:-6688}
      - USE_HTTPS=false
    ports:
      - "${FRONTEND_PORT:-8004}:80"
      - "443:443"
    networks:
      hoj-network:
        ipv4_address: 172.20.0.6

  hoj-rsync-master:
    image: registry.cn-shenzhen.aliyuncs.com/hcode/hoj_rsync:1.0
    container_name: hoj-rsync-master
    volumes:
      - ${HOJ_DATA_DIRECTORY}/testcase:/hoj/testcase:ro
    environment:
      - RSYNC_MODE=master
      - RSYNC_USER=hojrsync
      - RSYNC_PASSWORD=${RSYNC_PASSWORD:-hoj123456}
    ports:
      - "0.0.0.0:873:873"

  hoj-mysql-checker:
    build:
      context: ../../src/mysql-checker
      dockerfile: Dockerfile
    image: myhoj/mysql-checker:v2
    container_name: hoj-mysql-checker
    depends_on:
      - hoj-mysql
    links:
      - hoj-mysql:mysql
    environment:
      - MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD:-hoj123456}
    networks:
      hoj-network:
        ipv4_address: 172.20.0.7

  hoj-autohealth:
    restart: always
    container_name: hoj-autohealth
    image: willfarrell/autoheal
    environment:
      - AUTOHEAL_CONTAINER_LABEL=all
    volumes:
      - /var/run/docker.sock:/var/run/docker.sock
networks:
   hoj-network:
     driver: bridge
     ipam:
       config:
         - subnet: ${SUBNET:-172.20.0.0/16}
DOCKERCOMPOSE_EOF

    # ---- distributed/main/.env ----
    cat > "${D}/distributed/main/.env" << EOF
HOJ_DATA_DIRECTORY=../../hoj
REDIS_HOST=172.20.0.2
REDIS_PORT=${WIZ_REDIS_PORT:-6379}
REDIS_PASSWORD=${GEN_REDIS_PW}
MYSQL_HOST=172.20.0.3
MYSQL_PUBLIC_HOST=${WIZ_MAIN_IP:-172.20.0.3}
MYSQL_PUBLIC_PORT=${WIZ_MYSQL_PUBLIC_PORT:-3306}
MYSQL_ROOT_PASSWORD=${GEN_MYSQL_PW}
NACOS_HOST=172.20.0.4
NACOS_PORT=${WIZ_NACOS_PORT:-8848}
NACOS_USERNAME=root
NACOS_PASSWORD=${GEN_NACOS_PW}
# frontend前端服务的配置
FRONTEND_PORT=${WIZ_FRONTEND_PORT:-8004}
BACKEND_HOST=172.20.0.5
BACKEND_PORT=${WIZ_BACKEND_PORT:-6688}
JWT_TOKEN_SECRET=${GEN_JWT_SECRET}
JWT_TOKEN_EXPIRE=86400
JWT_TOKEN_FRESH_EXPIRE=43200
CASDOOR_ENABLED=${AUTH_ENABLED}
CASDOOR_ENDPOINT=${WIZ_CASDOOR_ENDPOINT:-http://localhost:8000}
CASDOOR_ISSUER=${WIZ_CASDOOR_ISSUER:-http://localhost:8000}
CASDOOR_CLIENT_ID=${WIZ_CASDOOR_CLIENT_ID:-}
CASDOOR_CLIENT_SECRET=${WIZ_CASDOOR_CLIENT_SECRET:-}
CASDOOR_ORGANIZATION=${WIZ_CASDOOR_ORGANIZATION:-broj}
CASDOOR_APPLICATION=${WIZ_CASDOOR_APPLICATION:-broj}
CASDOOR_REDIRECT_URI=${WIZ_CASDOOR_REDIRECT_URI:-http://localhost:${WIZ_FRONTEND_PORT:-8004}/auth/callback}
CASDOOR_DOGTI_REDIRECT_URI=${WIZ_CASDOOR_DOGTI_REDIRECT_URI:-http://localhost:8070/auth/callback}
CASDOOR_AUTO_PROVISION=${WIZ_CASDOOR_AUTO_PROVISION:-false}
CASDOOR_ALLOW_INSECURE_ENDPOINT=${WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT:-false}
JUDGE_TOKEN=${GEN_JUDGE_TOKEN}
EMAIL_SERVER_HOST=smtp.qq.com
EMAIL_SERVER_PORT=465
EMAIL_USERNAME=your_email_username
EMAIL_PASSWORD=your_email_password
HDU_ACCOUNT_USERNAME_LIST=username1,username2
HDU_ACCOUNT_PASSWORD_LIST=password1,password2
CF_ACCOUNT_USERNAME_LIST=
CF_ACCOUNT_PASSWORD_LIST=
POJ_ACCOUNT_USERNAME_LIST=
POJ_ACCOUNT_PASSWORD_LIST=
ATCODER_ACCOUNT_USERNAME_LIST=
ATCODER_ACCOUNT_PASSWORD_LIST=
SPOJ_ACCOUNT_USERNAME_LIST=
SPOJ_ACCOUNT_PASSWORD_LIST=
LIBRE_ACCOUNT_USERNAME_LIST=
LIBRE_ACCOUNT_PASSWORD_LIST=
FORCED_UPDATE_REMOTE_JUDGE_ACCOUNT=false
# 微信小程序配置（appid/secret/订阅模板id，上线前填真实值）
WECHAT_APPID=
WECHAT_SECRET=
WECHAT_TMPL_PUBLISH=
WECHAT_TMPL_DONE=
RSYNC_PASSWORD=${GEN_RSYNC_PW}
SUBNET=172.20.0.0/16
EOF

    # ---- distributed/judgeserver/docker-compose.yml ----
    cat > "${D}/distributed/judgeserver/docker-compose.yml" << 'DOCKERCOMPOSE_EOF'
services:

  hoj-judgeserver:
    build:
      context: ../../src/judgeserver
      dockerfile: Dockerfile
    image: myhoj/judgeserver:v2
    container_name: hoj-judgeserver
    restart: always
    volumes:
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/test_case:/judge/test_case
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/log:/judge/log
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/run:/judge/run
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/spj:/judge/spj
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/interactive:/judge/interactive
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/log/judgeserver:/judge/log/judgeserver
    environment:
      - TZ=Asia/Shanghai
      - JUDGE_SERVER_IP=${JUDGE_SERVER_IP}
      - JUDGE_SERVER_PORT=${JUDGE_SERVER_PORT:-8088}
      - JUDGE_SERVER_NAME=${JUDGE_SERVER_NAME}
      - NACOS_URL=${NACOS_HOST}:${NACOS_PORT}
      - NACOS_USERNAME=${NACOS_USERNAME:-root}
      - NACOS_PASSWORD=${NACOS_PASSWORD:-hoj123456}
      - MAX_TASK_NUM=${MAX_TASK_NUM:--1}
      - REMOTE_JUDGE_OPEN=${REMOTE_JUDGE_OPEN:-true}
      - REMOTE_JUDGE_MAX_TASK_NUM=${REMOTE_JUDGE_MAX_TASK_NUM:--1}
      - PARALLEL_TASK=${PARALLEL_TASK:-default}
      - WECHAT_APPID=${WECHAT_APPID:-}
      - WECHAT_SECRET=${WECHAT_SECRET:-}
      - WECHAT_TMPL_PUBLISH=${WECHAT_TMPL_PUBLISH:-}
      - WECHAT_TMPL_DONE=${WECHAT_TMPL_DONE:-}
    ports:
      - ${JUDGE_SERVER_PORT:-8088}:${JUDGE_SERVER_PORT:-8088}
    healthcheck:
      test: curl -f http://localhost:${JUDGE_SERVER_PORT:-8088}/version || exit 1
      interval: 30s
      timeout: 10s
      retries: 3
    shm_size: 512mb
    privileged: true
    networks:
      - hoj-judge

  hoj-rsync-slave:
    image: registry.cn-shenzhen.aliyuncs.com/hcode/hoj_rsync:1.0
    container_name: hoj-rsync-slave
    restart: always
    volumes:
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/test_case:/hoj/testcase
      - ${HOJ_JUDGESERVER_DATA_DIRECTORY}/log:/hoj/log
    environment:
      - RSYNC_MODE=slave
      - RSYNC_USER=hojrsync
      - RSYNC_PASSWORD=${RSYNC_PASSWORD}
      - RSYNC_MASTER_ADDR=${RSYNC_MASTER_ADDR}
    ports:
      - "0.0.0.0:873:873"
    networks:
      - hoj-judge

networks:
  hoj-judge:
    driver: bridge
DOCKERCOMPOSE_EOF

    # ---- distributed/judgeserver/.env ----
    cat > "${D}/distributed/judgeserver/.env" << EOF
HOJ_JUDGESERVER_DATA_DIRECTORY=./judge
# 必填：主部署机(main)的 IP，判题机通过它连接 Nacos（公网 IP 或可路由内网 IP）。
# 不能留空或使用占位符，否则判题机无法注册到 Nacos。'./deploy.sh judgeserver' 启动前会校验。
NACOS_HOST=${WIZ_MAIN_IP}
NACOS_PORT=${WIZ_NACOS_PORT:-8848}
NACOS_USERNAME=root
NACOS_PASSWORD=${GEN_NACOS_PW}
JUDGE_SERVER_IP=${WIZ_JUDGE_IP:-172.20.0.7}
JUDGE_SERVER_PORT=${WIZ_JUDGE_SERVER_PORT:-8088}
JUDGE_SERVER_NAME=judger-1
MAX_TASK_NUM=-1
REMOTE_JUDGE_OPEN=true
REMOTE_JUDGE_MAX_TASK_NUM=-1
PARALLEL_TASK=default
# 微信小程序配置（appid/secret/订阅模板id，上线前填真实值）
WECHAT_APPID=
WECHAT_SECRET=
WECHAT_TMPL_PUBLISH=
WECHAT_TMPL_DONE=
RSYNC_MASTER_ADDR=${WIZ_MAIN_IP:-127.0.0.1}
RSYNC_PASSWORD=${GEN_RSYNC_PW}
EOF

    # 复制 nacos.sql 和 bcrypt 文件（如已存在）
    if [ -f "${SQL_DIR}/nacos.sql" ]; then
        cp "${SQL_DIR}/nacos.sql" "${D}/src/mysql/nacos.sql"
        log_info "已复制 nacos.sql"
    else
        log_warn "nacos.sql 不存在于 ${SQL_DIR}，请手动复制"
    fi

    if [ -f "${MYHOJ_DEPLOY_DIR}/src/mysql/bcrypt" ]; then
        log_info "bcrypt 二进制文件已存在"
    else
        log_warn "bcrypt 文件不存在，mysql 本地构建可能失败（如使用远程镜像则忽略）"
    fi

    log_info "myhoj-deploy 目录结构初始化完成: ${D}"
    echo ""
    echo "  myhoj-deploy/"
    echo "  ├── standAlone/"
    echo "  │   ├── docker-compose.yml"
    echo "  │   └── .env"
    echo "  ├── distributed/"
    echo "  │   ├── main/"
    echo "  │   └── judgeserver/"
    echo "  ├── src/"
    echo "  │   ├── backend/"
    echo "  │   ├── frontend/"
    echo "  │   ├── mysql/"
    echo "  │   ├── mysql-checker/"
    echo "  │   └── rsync/"
    echo "  └── hoj/    (数据持久化目录)"
    echo ""
}

# =============================================================================
# 同步构建产物
# =============================================================================

sync_artifacts() {
    log_step "同步构建产物到 myhoj-deploy..."

    local D="${MYHOJ_DEPLOY_DIR}"

    # 检查 myhoj-deploy 目录是否存在
    if [ ! -d "${D}" ]; then
        log_error "myhoj-deploy 目录不存在: ${D}"
        log_info "请先运行 './deploy.sh init' 初始化目录结构"
        exit 1
    fi

    # 模板漂移提示：旧版模板曾用 nginx:1.15-alpine（现为 1.30-alpine），
    # 若 myhoj-deploy 由旧版脚本生成，Dockerfile 不会随 sync 自动更新。
    if [ -f "${D}/src/frontend/Dockerfile" ] && grep -q "nginx:1.15-alpine" "${D}/src/frontend/Dockerfile"; then
        log_warn "检测到 ${D}/src/frontend/Dockerfile 仍使用旧版 nginx:1.15-alpine（当前模板为 nginx:1.30-alpine）。"
        log_warn "  该文件不会随 sync 自动更新，请手动改回 nginx:1.30-alpine，或在备份数据后重新 './deploy.sh init'。"
    fi

    # 1. 复制后端 JAR
    local jar_src="${BACKEND_DIR}/DataBackup/target/${BACKEND_JAR_NAME}"
    if [ -f "${jar_src}" ]; then
        cp "${jar_src}" "${D}/src/backend/"
        log_info "已复制后端 JAR: ${BACKEND_JAR_NAME} → src/backend/"
    else
        log_error "后端 JAR 不存在: ${jar_src}"
        log_info "请先运行 './deploy.sh build' 构建项目"
        exit 1
    fi

    # 2. 复制 JudgeServer JAR（重命名为 app.jar，供 src/judgeserver/Dockerfile COPY）
    local judge_jar_src="${BACKEND_DIR}/JudgeServer/target/${JUDGE_SERVER_JAR_NAME}"
    if [ -f "${judge_jar_src}" ]; then
        cp "${judge_jar_src}" "${D}/src/judgeserver/app.jar"
        log_info "已复制 JudgeServer JAR: ${JUDGE_SERVER_JAR_NAME} → src/judgeserver/app.jar"
    else
        log_warn "JudgeServer JAR 不存在: ${judge_jar_src}，跳过（沿用远程镜像原版 JAR）"
    fi

    # 3. 复制前端 dist
    local dist_src="${FRONTEND_DIR}/dist"
    if [ -d "${dist_src}" ]; then
        local html_tmp="${D}/src/frontend/.html.new"
        local html_old="${D}/src/frontend/.html.previous"
        rm -rf "${html_tmp}"
        rm -rf "${html_old}"
        mkdir -p "${html_tmp}"
        cp -a "${dist_src}/." "${html_tmp}/"
        [ ! -e "${D}/src/frontend/html" ] || mv "${D}/src/frontend/html" "${html_old}"
        if ! mv "${html_tmp}" "${D}/src/frontend/html"; then
            [ ! -e "${html_old}" ] || mv "${html_old}" "${D}/src/frontend/html"
            log_error "前端 dist 切换失败，已保留原内容"
            exit 1
        fi
        rm -rf "${html_old}"
        log_info "已复制前端 dist → src/frontend/html/"
    else
        log_warn "前端 dist 不存在: ${dist_src}，跳过"
    fi

    # 4. 复制滚榜页面
    if [ -d "${SCROLL_BOARD_DIR}" ]; then
        local scroll_tmp="${D}/src/frontend/.scrollBoard.new"
        local scroll_old="${D}/src/frontend/.scrollBoard.previous"
        rm -rf "${scroll_tmp}"
        rm -rf "${scroll_old}"
        mkdir -p "${scroll_tmp}"
        cp -a "${SCROLL_BOARD_DIR}/." "${scroll_tmp}/"
        [ ! -e "${D}/src/frontend/scrollBoard" ] || mv "${D}/src/frontend/scrollBoard" "${scroll_old}"
        if ! mv "${scroll_tmp}" "${D}/src/frontend/scrollBoard"; then
            [ ! -e "${scroll_old}" ] || mv "${scroll_old}" "${D}/src/frontend/scrollBoard"
            log_error "滚榜页面切换失败，已保留原内容"
            exit 1
        fi
        rm -rf "${scroll_old}"
        log_info "已复制滚榜页面 → src/frontend/scrollBoard/"
    else
        log_warn "滚榜目录不存在，跳过"
    fi

    # 5. 复制 SQL 文件
    if [ -f "${SQL_DIR}/hoj.sql" ]; then
        cp "${SQL_DIR}/hoj.sql" "${D}/src/mysql/"
        log_info "已复制 hoj.sql → src/mysql/"
    else
        log_warn "hoj.sql 不存在，跳过"
    fi

    # 6. 复制数据库迁移脚本（表结构 DDL，供 src/mysql-checker 容器应用）
    local migrations_dst="${D}/src/mysql-checker/migrations"
    rm -rf "${migrations_dst}"
    mkdir -p "${migrations_dst}"
    local migration_sql
    for migration_sql in "${SQL_DIR}/hoj-pk-chat-update.sql" "${SQL_DIR}/hoj-assignment-update.sql" "${SQL_DIR}/hoj-wechat-update.sql" "${SQL_DIR}/hoj-presence-update.sql" "${SQL_DIR}/hoj-casdoor-update.sql" "${SQL_DIR}/hoj-dynamic-rating-update.sql" "${SQL_DIR}/hoj-problem-push.sql" "${SQL_DIR}/hoj-dogti-update.sql" "${SQL_DIR}/hoj-phone-update.sql"; do
        if [ -f "${migration_sql}" ]; then
            cp "${migration_sql}" "${migrations_dst}/"
            log_info "已复制迁移脚本: $(basename "${migration_sql}") → src/mysql-checker/migrations/"
        else
            log_warn "迁移脚本不存在，跳过: ${migration_sql}"
        fi
    done

    log_info "构建产物同步完成!"
}

apply_database_migrations() {
    # 数据库增量脚本列表（保持幂等，按顺序应用；缺文件仅警告跳过）
    local migration_files=(
        "${SQL_DIR}/hoj-pk-chat-update.sql"
        "${SQL_DIR}/hoj-assignment-update.sql"
        "${SQL_DIR}/hoj-wechat-update.sql"
        "${SQL_DIR}/hoj-presence-update.sql" "${SQL_DIR}/hoj-casdoor-update.sql"
        "${SQL_DIR}/hoj-dynamic-rating-update.sql"
        "${SQL_DIR}/hoj-problem-push.sql"
        "${SQL_DIR}/hoj-dogti-update.sql"
        "${SQL_DIR}/hoj-phone-update.sql"
    )
    local mysql_container="${MYSQL_CONTAINER_NAME:-hoj-mysql}"

    log_step "等待 MySQL 就绪..."
    local attempt
    for attempt in $(seq 1 30); do
        if docker exec "${mysql_container}" sh -c 'mysqladmin ping -h localhost -u root -p"$MYSQL_ROOT_PASSWORD" --silent' >/dev/null 2>&1; then
            break
        fi
        sleep 2
    done

    if ! docker exec "${mysql_container}" sh -c 'mysqladmin ping -h localhost -u root -p"$MYSQL_ROOT_PASSWORD" --silent' >/dev/null 2>&1; then
        log_error "MySQL 未在限定时间内就绪，未应用数据库增量"
        exit 1
    fi

    local migration_file
    for migration_file in "${migration_files[@]}"; do
        if [ ! -f "${migration_file}" ]; then
            log_warn "数据库增量脚本不存在，跳过: ${migration_file}"
            continue
        fi

        # 安全护栏：迁移只允许表结构 DDL（CREATE/ALTER/DROP PROCEDURE），
        # 禁止任何会改动或清空数据的语句（DROP TABLE / TRUNCATE / DELETE / INSERT / UPDATE ... SET）。
        # 不碰业务数据，只更新表结构。
        if grep -qiE 'DROP[[:space:]]+TABLE|TRUNCATE[[:space:]]+TABLE|DELETE[[:space:]]+FROM|INSERT[[:space:]]+INTO|UPDATE[[:space:]]+[A-Za-z_`]+[[:space:]]+SET' "${migration_file}"; then
            log_error "数据库增量脚本含数据操作语句，已拒绝执行（只允许表结构 DDL）: ${migration_file}"
            exit 1
        fi

        log_step "应用数据库增量: $(basename "${migration_file}")..."
        docker exec -i "${mysql_container}" sh -c 'exec mysql -u root -p"$MYSQL_ROOT_PASSWORD" hoj' < "${migration_file}"
        log_info "$(basename "${migration_file}") 已应用"
    done
}

# =============================================================================
# Docker 部署控制
# =============================================================================

deploy_judgeserver() {
    local jar_src="${BACKEND_DIR}/JudgeServer/target/${JUDGE_SERVER_JAR_NAME}"
    local container="${JUDGE_SERVER_CONTAINER_NAME}"
    local jar_dst="/judge/server/app.jar"

    # 若存在分布式判题机 .env，先校验 NACOS_HOST 已填写，避免判题机无法注册
    check_judgeserver_env

    if [ ! -f "${jar_src}" ]; then
        log_warn "JudgeServer JAR 不存在: ${jar_src}"
        log_warn "跳过本地热替换，沿用镜像自带 JAR（先运行 './deploy.sh build' 构建）"
        return 0
    fi

    if ! docker ps --format '{{.Names}}' | grep -qx "${container}"; then
        log_warn "JudgeServer 容器未运行: ${container}，跳过 JAR 热替换"
        return 0
    fi

    log_step "部署 JudgeServer JAR（热替换容器内 JAR）..."

    # 首次备份容器内原 JAR（幂等，已备份则跳过）
    if ! docker exec "${container}" sh -c "test -f ${jar_dst}.bak" >/dev/null 2>&1; then
        docker exec "${container}" sh -c "cp -n ${jar_dst} ${jar_dst}.bak" 2>/dev/null || true
        log_info "已备份容器内原 JAR: ${jar_dst}.bak"
    fi

    docker cp "${jar_src}" "${container}:${jar_dst}"
    docker restart "${container}"
    log_info "JudgeServer JAR 已更新并重启: ${container}"
}

# 校验关键密钥非空（防误留空/默认值导致弱口令上线）
check_secrets() {
    local env_file="${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}/.env"
    [ -f "$env_file" ] || return 0
    local bad="" key val
    while IFS='=' read -r key val; do
        case "$key" in
            JWT_TOKEN_SECRET|JUDGE_TOKEN|REDIS_PASSWORD|MYSQL_ROOT_PASSWORD|NACOS_PASSWORD)
                val="$(printf '%s' "$val" | tr -d '[:space:]')"
                if [ -z "$val" ] || [ "$val" = "default" ]; then
                    bad="${bad}${key} "
                fi
                ;;
        esac
    done < "$env_file"
    if [ -n "$bad" ]; then
        log_error "以下关键密钥为空或为默认值，拒绝启动：${bad}"
        log_error "  请编辑 ${env_file} 填入安全值后重试（或重新 './deploy.sh init' 生成随机密钥）。"
        exit 1
    fi
}

# 校验分布式判题机 .env：NACOS_HOST 必须已填写（不能是占位符或空）
check_judgeserver_env() {
    local env_file="${MYHOJ_DEPLOY_DIR}/distributed/judgeserver/.env"
    [ -f "$env_file" ] || return 0
    local nacos_host="" key val
    while IFS='=' read -r key val; do
        [ "$key" = "NACOS_HOST" ] && nacos_host="$(printf '%s' "$val" | tr -d '[:space:]')"
    done < "$env_file"
    if [ -z "$nacos_host" ]; then
        log_error "分布式判题机 .env 的 NACOS_HOST 未填写（不能为空或占位符）。"
        log_error "  请编辑 ${env_file}，将 NACOS_HOST 设为主部署机(main)的 IP 后重试。"
        exit 1
    fi
}

# 从 standAlone/.env 读取单个键值（不存在或为空时返回默认值）
env_get() {
    local key="$1" default="$2" file="${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}/.env"
    [ -f "$file" ] || { printf '%s' "$default"; return 0; }
    local val
    val="$(sed -n "s/^[[:space:]]*${key}=//p" "$file" | head -n 1 | tr -d '\r')"
    if [ -z "$val" ]; then printf '%s' "$default"; else printf '%s' "$val"; fi
}

# 原地更新 .env 单个键，不回显值（用于认证密钥等敏感配置）。
env_set() {
    local file="$1" key="$2" value="$3" tmp="${1}.tmp.$$"
    ENV_SET_KEY="$key" ENV_SET_VALUE="$value" awk '
        BEGIN { found=0 }
        $0 ~ "^" ENVIRON["ENV_SET_KEY"] "=" {
            print ENVIRON["ENV_SET_KEY"] "=" ENVIRON["ENV_SET_VALUE"]
            found=1
            next
        }
        { print }
        END { if (!found) print ENVIRON["ENV_SET_KEY"] "=" ENVIRON["ENV_SET_VALUE"] }
    ' "$file" > "$tmp"
    mv "$tmp" "$file"
}

apply_wizard_auth_config() {
    [ -n "${WIZ_AUTH_MODE:-}" ] || return 0
    local file="${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}/.env"
    [ -f "$file" ] || { log_error "认证配置目标不存在: ${file}"; exit 1; }
    local enabled=false
    [ "$WIZ_AUTH_MODE" = "casdoor" ] && enabled=true
    env_set "$file" CASDOOR_ENABLED "$enabled"
    env_set "$file" CASDOOR_ENDPOINT "${WIZ_CASDOOR_ENDPOINT:-http://localhost:8000}"
    env_set "$file" CASDOOR_ISSUER "${WIZ_CASDOOR_ISSUER:-http://localhost:8000}"
    env_set "$file" CASDOOR_CLIENT_ID "${WIZ_CASDOOR_CLIENT_ID:-}"
    env_set "$file" CASDOOR_CLIENT_SECRET "${WIZ_CASDOOR_CLIENT_SECRET:-}"
    env_set "$file" CASDOOR_ORGANIZATION "${WIZ_CASDOOR_ORGANIZATION:-broj}"
    env_set "$file" CASDOOR_APPLICATION "${WIZ_CASDOOR_APPLICATION:-broj}"
    env_set "$file" CASDOOR_REDIRECT_URI "${WIZ_CASDOOR_REDIRECT_URI:-}"
    env_set "$file" CASDOOR_DOGTI_REDIRECT_URI "${WIZ_CASDOOR_DOGTI_REDIRECT_URI:-}"
    env_set "$file" CASDOOR_AUTO_PROVISION "${WIZ_CASDOOR_AUTO_PROVISION:-false}"
    env_set "$file" CASDOOR_ALLOW_INSECURE_ENDPOINT "${WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT:-false}"
    log_info "登录方式已写入部署配置: $([ "$enabled" = true ] && echo 'Casdoor 统一登录' || echo 'OJ 原生登录')"
}

check_auth_config() {
    [ "$(env_get CASDOOR_ENABLED false)" = "true" ] || return 0
    local key value
    for key in CASDOOR_ENDPOINT CASDOOR_ISSUER CASDOOR_CLIENT_ID CASDOOR_CLIENT_SECRET \
               CASDOOR_ORGANIZATION CASDOOR_APPLICATION CASDOOR_REDIRECT_URI CASDOOR_DOGTI_REDIRECT_URI; do
        value="$(env_get "$key" "")"
        if [ -z "$value" ]; then
            log_error "已选择 Casdoor 统一登录，但 ${key} 未配置。"
            exit 1
        fi
        if ! auth_value_safe "$value"; then
            log_error "Casdoor 配置 ${key} 包含无法安全写入 .env/YAML 的字符。"
            exit 1
        fi
    done
}

# 若 backup 下存在形如 hoj_YYYY-MM-DD_hh-mm-ss_*.tar.gz 的数据卷全量备份，
# 则在启动容器前先还原其中的文件部分（testcase/file/判题文件），并排除 data/（MySQL/Redis）。
# 数据库另由 restore_database_backup 从 SQL dump 还原，避免整卷还原带回过期密码。
restore_hoj_backup() {
    # 取最新一份备份（ls -1t 按修改时间倒序）
    local backup
    backup="$(ls -1t "${BACKUP_DIR}"/hoj_*.tar.gz 2>/dev/null | head -n 1)"
    if [ -z "$backup" ]; then
        log_info "未发现 hoj_*.tar.gz 数据卷备份，跳过数据卷还原"
        return 0
    fi

    # 是否恢复由向导/调用方决定：WIZ_RESTORE_HOJ=yes 才执行，no 则跳过；
    # 未设置时交互确认（无终端默认不恢复，避免误清数据卷）。
    if [ "$WIZ_RESTORE_HOJ" = "no" ]; then
        log_info "检测到数据卷备份 $(basename "${backup}")，已选择不恢复，跳过。"
        return 0
    fi
    if [ "$WIZ_RESTORE_HOJ" != "yes" ]; then
        local ans=""
        if [ -t 0 ]; then
            log_warn "检测到数据卷备份: $(basename "${backup}")"
            read -r -p "  是否清空现有 hoj/ 的文件部分并从该备份还原（不含数据库）？(Y/n) " ans
            # 交互式下直接回车视为确认（= y）；无终端（非 -t 0）仍默认不恢复，避免误清数据卷
            ans="${ans:-y}"
        fi
        if [ "${ans,,}" != "y" ]; then
            log_info "跳过数据卷还原（未确认）。"
            return 0
        fi
    fi

    log_step "检测到数据卷备份: $(basename "${backup}")"
    log_warn "将清空现有 hoj/ 的文件部分并从该备份还原（不含数据库），随后再启动容器。"

    # 备份顶层为 hoj/，解到 myhoj-deploy 根即可落回 ${MYHOJ_DEPLOY_DIR}/hoj。
    # 只清空并还原文件部分（file/testcase/judge/log），保留 data/（MySQL/Redis）不动：
    #   - 数据库由 restore_database_backup 从 SQL dump 单独还原（整卷还原会带回过期 root 密码）；
    #   - Redis 是纯缓存，无需还原。
    # 全程在容器内以 root 执行：既能删除 root 属主的旧文件，又能保留备份内文件的原始属主。
    log_info "清空并还原数据卷文件部分（排除数据库）: ${MYHOJ_DEPLOY_DIR}/hoj"
    if ! docker run --rm --user root \
        -v "${MYHOJ_DEPLOY_DIR}:/work" \
        -v "${backup}:/backup.tar.gz:ro" \
        mysql:8.0 sh -c 'rm -rf /work/hoj/file /work/hoj/testcase /work/hoj/judge /work/hoj/log && mkdir -p /work/hoj && tar -xzf /backup.tar.gz -C /work --exclude="hoj/data"' >/dev/null 2>&1; then
        log_error "数据卷还原失败，请检查备份文件是否完整: ${backup}"
        exit 1
    fi

    log_info "数据卷文件部分已从备份还原: $(basename "${backup}")"
}

# 按文件名中的备份时间选择最新数据库备份，避免上传/复制修改 mtime 后选到旧备份。
# 兼容旧 SQL 文件；同一时刻同名 SQL/ZIP 并存时优先 ZIP，不使用手工解压的旧副本。
find_latest_database_backup() {
    local backup name timestamp latest="" latest_timestamp="" LC_ALL=C
    for backup in "${BACKUP_DIR}"/hoj_*.sql "${BACKUP_DIR}"/hoj_*_mysql_*.zip; do
        [ -f "$backup" ] || continue
        name="${backup##*/}"
        if [[ "$name" =~ ^hoj_([0-9]{4}-[0-9]{2}-[0-9]{2})([_-]([0-9]{2}-[0-9]{2}-[0-9]{2}))? ]]; then
            timestamp="${BASH_REMATCH[1]}_${BASH_REMATCH[3]:-00-00-00}"
            if [[ "$timestamp" > "$latest_timestamp" ||
                  ( "$timestamp" = "$latest_timestamp" && "$backup" > "$latest" ) ]]; then
                latest="$backup"
                latest_timestamp="$timestamp"
            fi
        fi
    done
    [ -z "$latest" ] || printf '%s\n' "$latest"
}

# 先完整读取备份再原子替换种子；ZIP 内允许有目录，但必须只有一个非空 SQL。
# 直接读取成员内容，不按包内路径解压，避免生成 www/backup/... 或覆盖外部文件。
prepare_database_seed() {
    if ! command -v python3 >/dev/null 2>&1; then
        log_error "恢复数据库备份需要 Python 3（使用标准库读取并校验 ZIP），请先安装 python3。"
        return 1
    fi
    python3 - "$1" "$2" <<'PY'
import contextlib
import os
from pathlib import Path
import shutil
import sys
import tempfile
import zipfile

backup, seed = map(Path, sys.argv[1:])
temporary = None
try:
    with contextlib.ExitStack() as stack:
        if backup.suffix == ".zip":
            archive = stack.enter_context(zipfile.ZipFile(backup))
            members = [item for item in archive.infolist()
                       if not item.is_dir() and item.filename.lower().endswith(".sql")]
            if len(members) != 1 or members[0].file_size == 0:
                raise ValueError("ZIP 必须包含且仅包含一个非空 SQL 文件")
            if archive.testzip() is not None:
                raise ValueError("ZIP 完整性校验失败")
            source = stack.enter_context(archive.open(members[0]))
        else:
            if backup.stat().st_size == 0:
                raise ValueError("SQL 备份为空")
            source = stack.enter_context(backup.open("rb"))

        seed.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.NamedTemporaryFile(dir=seed.parent, prefix=".hoj-restore-", delete=False) as output:
            temporary = Path(output.name)
            output.write(b"CREATE DATABASE IF NOT EXISTS `hoj` DEFAULT CHARACTER SET utf8mb4;\nUSE `hoj`;\n")
            shutil.copyfileobj(source, output, length=1024 * 1024)
        # MySQL entrypoint 以容器内 mysql 用户读取只读挂载的种子，不能保留临时文件的 0600。
        temporary.chmod(0o644)
        os.replace(temporary, seed)
        temporary = None
except Exception as exc:
    # 不输出 SQL 内容，失败也不能继续清库或回退到旧备份。
    print(f"数据库备份准备失败（{type(exc).__name__}），请检查文件完整性、SQL 数量及目录权限。", file=sys.stderr)
    sys.exit(1)
finally:
    if temporary is not None:
        temporary.unlink(missing_ok=True)
PY
}

# 若 backup 下存在 SQL 或 MySQL ZIP 全量备份，则在启动正式数据库容器前
# 先清空 MySQL 数据目录并借助 hoj_database 镜像的 init 流程还原该备份（含重建 nacos）。
restore_database_backup() {
    # 向导已确认时使用同一文件，避免构建期间收到新备份后恢复对象发生变化。
    local backup
    backup="${DATABASE_BACKUP_FILE:-$(find_latest_database_backup)}"
    if [ -z "$backup" ]; then
        log_info "未发现 hoj_*.sql / hoj_*_mysql_*.zip 数据库备份，跳过数据库还原"
        return 0
    fi

    # 是否恢复由向导/调用方决定：WIZ_RESTORE_BACKUP=yes 才执行，no 则跳过；
    # 未设置时交互确认（无终端默认不恢复，避免误清库）。
    if [ "$WIZ_RESTORE_BACKUP" = "no" ]; then
        log_info "检测到备份 $(basename "${backup}")，已选择不恢复，跳过。"
        return 0
    fi
    if [ "$WIZ_RESTORE_BACKUP" != "yes" ]; then
        local ans=""
        if [ -t 0 ]; then
            log_warn "检测到数据库备份: $(basename "${backup}")"
            read -r -p "  是否清空现有 MySQL 数据并从该备份还原？(Y/n) " ans
            # 交互式下直接回车视为确认（= y）；无终端（非 -t 0）仍默认不恢复，避免误清库
            ans="${ans:-y}"
        fi
        if [ "${ans,,}" != "y" ]; then
            log_info "跳过数据库还原（未确认）。"
            return 0
        fi
    fi

    log_step "检测到数据库备份: $(basename "${backup}")"
    log_warn "将清空现有 MySQL 数据并从该备份还原，随后再启动数据库容器。"

    local data_dir="${MYHOJ_DEPLOY_DIR}/hoj/data/mysql/data"
    local seed="${MYHOJ_DEPLOY_DIR}/src/mysql/hoj.sql"
    local nacos_seed="${MYHOJ_DEPLOY_DIR}/src/mysql/nacos.sql"
    # nacos 镜像版本从 compose 读取，保证 schema 与运行中的 nacos server 版本一致
    local nacos_image
    nacos_image="$(sed -n 's/^[[:space:]]*image:[[:space:]]*\(nacos\/nacos-server:[^[:space:]]*\).*/\1/p' "${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}/docker-compose.yml" | head -n 1)"
    nacos_image="${nacos_image:-nacos/nacos-server:v2.4.3}"
    local mysql_pw nacos_user nacos_pw
    mysql_pw="$(env_get MYSQL_ROOT_PASSWORD hoj123456)"
    nacos_user="$(env_get NACOS_USERNAME root)"
    nacos_pw="$(env_get NACOS_PASSWORD hoj123456)"

    # 1) 备份是 mysqldump 单库导出（无 CREATE DATABASE / USE），
    #    而镜像 init 脚本 run.sh 直接 source hoj.sql（原版自带建库），故补齐前缀。
    log_info "生成还原种子: ${seed}"
    if ! prepare_database_seed "$backup" "$seed"; then
        log_error "备份校验/解压失败，未清空 MySQL 数据目录，终止还原。"
        exit 1
    fi

    # 1b) 镜像内置 nacos.sql 是 1.x 旧版（缺 encrypted_data_key 等列），与运行中的
    #     nacos v2.x 不兼容；从 nacos 镜像提取其官方 mysql-schema.sql 作为种子。
    log_info "生成 nacos schema 种子: ${nacos_seed}"
    {
        echo "CREATE DATABASE IF NOT EXISTS \`nacos\` DEFAULT CHARACTER SET utf8 COLLATE utf8_general_ci;"
        echo "USE \`nacos\`;"
        docker run --rm --entrypoint sh "${nacos_image}" -c 'cat /home/nacos/conf/mysql-schema.sql' 2>/dev/null
    } > "${nacos_seed}"

    # 2) 清空 MySQL 数据目录（容器内以 root 执行，规避宿主机 dnsmasq/root 属主权限问题）
    log_info "清空 MySQL 数据目录: ${data_dir}"
    if [ -d "${data_dir}" ]; then
        if ! docker run --rm --user root \
            -v "${data_dir}:/var/lib/mysql" \
            mysql:8.0 sh -c 'find /var/lib/mysql -mindepth 1 -delete' >/dev/null 2>&1; then
            log_error "清空 MySQL 数据目录失败，终止还原，避免向非空库导入。"
            exit 1
        fi
    fi

    # 3) 用 hoj_database 镜像启动一次性容器：挂载空数据目录 + 还原种子，
    #    让镜像自身 init 流程 source 备份并重建 nacos，完成后停止，
    #    实现“先还原、后启动正式数据库容器”。
    local tmp_name="hoj-mysql-restore-$$"
    RESTORE_TMP_NAME="$tmp_name"
    cleanup_restore_container() {
        if [ -n "${RESTORE_TMP_NAME:-}" ]; then
            docker rm -f "${RESTORE_TMP_NAME}" >/dev/null 2>&1 || true
            RESTORE_TMP_NAME=""
        fi
    }
    trap cleanup_restore_container EXIT
    log_info "运行一次性还原容器: ${tmp_name}"
    docker run -d --name "${tmp_name}" \
        -v "${data_dir}:/var/lib/mysql" \
        -v "${seed}:/usr/local/work/hoj.sql:ro" \
        -v "${nacos_seed}:/usr/local/work/nacos.sql:ro" \
        -e MYSQL_ROOT_PASSWORD="${mysql_pw}" \
        -e NACOS_USERNAME="${nacos_user}" \
        -e NACOS_PASSWORD="${nacos_pw}" \
        registry.cn-shenzhen.aliyuncs.com/hcode/hoj_database >/dev/null

    # 4) 等待还原完成。注意必须走 TCP（127.0.0.1:3306）：镜像 init 期间会先起一个
    #    仅监听 socket 的临时 server（port 0），此时 -h localhost 的 ping 已能通过，
    #    但 init 脚本（source 备份）尚未跑完；只有 init 完成后真正的 server 才会监听
    #    3306，故以 TCP 3306 可达作为“还原完成”的信号。
    local i ready=0
    for i in $(seq 1 150); do
        if docker exec "${tmp_name}" sh -c 'mysqladmin ping -h 127.0.0.1 -P 3306 -u root -p"$MYSQL_ROOT_PASSWORD" --silent' >/dev/null 2>&1; then
            ready=1
            break
        fi
        sleep 2
    done

    # 5) 停止并删除一次性容器（mysqld 优雅停库，数据目录保留还原结果）
    cleanup_restore_container
    trap - EXIT

    if [ "$ready" -ne 1 ]; then
        log_error "数据库还原超时（5 分钟未就绪），请检查备份文件是否完整: ${backup}"
        exit 1
    fi
    log_info "数据库已从备份还原: $(basename "${backup}")"
}

# 向 Nacos 发布 hoj-test.yml / hoj-prod.yml（用 .env 真实凭据；还原后 config_info 为空时后端冷启动需要它）。
# 后端(profile=test)读 hoj-test.yml，判题机(JudgeServer application.yml 硬编码 profile=prod)读 hoj-prod.yml，两份内容一致。
# 只发 hoj-test.yml 会让判题机回退默认密码 hoj123456 → Access denied 崩溃循环（后台看不到判题服务器）。
# 内容与后端 StartupRunner→ConfigUtils.buildYamlStr 生成的完全一致；凭据不打印。
publish_nacos_config() {
    local nacos_port nacos_user nacos_pw
    local mysql_host mysql_public_host mysql_public_port mysql_pw
    local redis_host redis_pw
    local jwt_secret jwt_expire jwt_fresh_expire judge_token
    local content auth_content token result i ready data_id

    nacos_port="$(env_get NACOS_PORT 8849)"
    nacos_user="$(env_get NACOS_USERNAME root)"
    nacos_pw="$(env_get NACOS_PASSWORD hoj123456)"

    # 与 standAlone/docker-compose.yml 中 hoj-backend 的 env 一一对应。
    # MYSQL_PORT/MYSQL_DATABASE_NAME/MYSQL_USERNAME/REDIS_PORT 在 compose 里硬编码；
    # 注意 REDIS_PORT=6379 是容器内网端口（.env 的 REDIS_PORT=6380 是宿主映射端口，别用混）。
    mysql_host="$(env_get MYSQL_HOST 172.20.0.3)"
    mysql_public_host="$(env_get MYSQL_PUBLIC_HOST 172.20.0.3)"
    mysql_public_port="$(env_get MYSQL_PUBLIC_PORT 3391)"
    mysql_pw="$(env_get MYSQL_ROOT_PASSWORD hoj123456)"
    redis_host="$(env_get REDIS_HOST 172.20.0.2)"
    redis_pw="$(env_get REDIS_PASSWORD hoj123456)"
    jwt_secret="$(env_get JWT_TOKEN_SECRET default)"
    jwt_expire="$(env_get JWT_TOKEN_EXPIRE 86400)"
    jwt_fresh_expire="$(env_get JWT_TOKEN_FRESH_EXPIRE 43200)"
    judge_token="$(env_get JUDGE_TOKEN default)"

    local casdoor_enabled casdoor_endpoint casdoor_issuer casdoor_client_id casdoor_client_secret
    local casdoor_organization casdoor_application casdoor_redirect casdoor_dogti_redirect casdoor_auto_provision
    casdoor_enabled="$(env_get CASDOOR_ENABLED false)"
    casdoor_endpoint="$(env_get CASDOOR_ENDPOINT http://localhost:8000)"
    casdoor_issuer="$(env_get CASDOOR_ISSUER http://localhost:8000)"
    casdoor_client_id="$(env_get CASDOOR_CLIENT_ID '')"
    casdoor_client_secret="$(env_get CASDOOR_CLIENT_SECRET '')"
    casdoor_organization="$(env_get CASDOOR_ORGANIZATION broj)"
    casdoor_application="$(env_get CASDOOR_APPLICATION broj)"
    casdoor_redirect="$(env_get CASDOOR_REDIRECT_URI http://localhost:8003/auth/callback)"
    casdoor_dogti_redirect="$(env_get CASDOOR_DOGTI_REDIRECT_URI http://localhost:8070/auth/callback)"
    casdoor_auto_provision="$(env_get CASDOOR_AUTO_PROVISION false)"
    casdoor_allow_insecure="$(env_get CASDOOR_ALLOW_INSECURE_ENDPOINT false)"

    content="hoj:
  jwt:
    secret: ${jwt_secret}
    expire: ${jwt_expire}
    checkRefreshExpire: ${jwt_fresh_expire}
    header: token
  judge:
    token: ${judge_token}
  db:
    host: ${mysql_host}
    port: 3306
    public-host: ${mysql_public_host}
    public-port: ${mysql_public_port}
    name: hoj
    username: root
    password: ${mysql_pw}
  redis:
    host: ${redis_host}
    port: 6379
    password: ${redis_pw}"

    auth_content="hoj:
  casdoor:
    enabled: ${casdoor_enabled}
    endpoint: \"${casdoor_endpoint}\"
    issuer: \"${casdoor_issuer}\"
    client-id: \"${casdoor_client_id}\"
    client-secret: \"${casdoor_client_secret}\"
    organization: \"${casdoor_organization}\"
    application: \"${casdoor_application}\"
    redirect-uri: \"${casdoor_redirect}\"
    dogti-redirect-uri: \"${casdoor_dogti_redirect}\"
    auto-provision: ${casdoor_auto_provision}
    allow-insecure-endpoint: ${casdoor_allow_insecure}"

    # 等 Nacos 就绪（同 compose healthcheck 的 readiness 探测，需身份头）
    ready=0
    for i in $(seq 1 60); do
        if curl -sf -o /dev/null -m 3 -H "serverIdentity: security" \
            "http://localhost:${nacos_port}/nacos/v1/console/health/readiness" 2>/dev/null; then
            ready=1
            break
        fi
        sleep 2
    done
    if [ "$ready" -ne 1 ]; then
        log_error "Nacos 未在限定时间内就绪，无法发布 Nacos 配置"
        return 1
    fi

    # 登录拿 accessToken（sed 提取，避免依赖 jq）
    token="$(curl -s -m 10 -X POST "http://localhost:${nacos_port}/nacos/v1/auth/users/login" \
        --data-urlencode "username=${nacos_user}" \
        --data-urlencode "password=${nacos_pw}" 2>/dev/null \
        | sed -n 's/.*"accessToken"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')"
    if [ -z "$token" ]; then
        log_error "Nacos 登录失败，无法发布配置（请确认 NACOS_PASSWORD 正确）"
        return 1
    fi

    # 后端读 hoj-test.yml、判题机读 hoj-prod.yml，两份内容一致，必须都发，缺一份对应服务起不来。
    local publish_failed=0
    for data_id in hoj-test.yml hoj-prod.yml; do
        result="$(curl -s -m 10 -X POST "http://localhost:${nacos_port}/nacos/v1/cs/configs" \
            --data-urlencode "dataId=${data_id}" \
            --data-urlencode "group=DEFAULT_GROUP" \
            --data-urlencode "type=yaml" \
            --data-urlencode "content=${content}" \
            --data-urlencode "accessToken=${token}" 2>/dev/null)"
        if [ "$result" = "true" ]; then
            log_info "已发布 Nacos 配置 ${data_id}（DEFAULT_GROUP）"
        else
            log_error "发布 ${data_id} 到 Nacos 失败（返回: ${result}）"
            publish_failed=1
        fi
    done
    result="$(curl -s -m 10 -X POST "http://localhost:${nacos_port}/nacos/v1/cs/configs" \
        --data-urlencode "dataId=hoj-casdoor.yml" \
        --data-urlencode "group=DEFAULT_GROUP" \
        --data-urlencode "type=yaml" \
        --data-urlencode "content=${auth_content}" \
        --data-urlencode "accessToken=${token}" 2>/dev/null)"
    if [ "$result" = "true" ]; then
        log_info "已发布认证模式配置 hoj-casdoor.yml（敏感值未输出）"
    else
        log_error "发布 hoj-casdoor.yml 失败（返回: ${result}）"
        publish_failed=1
    fi
    if [ "$publish_failed" -ne 0 ]; then
        return 1
    fi
}

docker_up() {
    log_step "启动 Docker 容器..."
    cd "${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}"

    # 启动前校验关键密钥，避免弱口令/默认密钥上线
    check_secrets
    check_auth_config

    # 停止现有容器
    log_info "停止现有容器..."
    $DOCKER_COMPOSE down 2>/dev/null || true

    # 存在数据卷/数据库全量备份时，先还原再启动容器（否则沿用现有/初始数据）。
    # restore_hoj_backup 只还原文件（testcase/file/判题文件，排除 data/）；
    # restore_database_backup 从 SQL dump 还原数据库，两者各司其职、互不冲突。
    restore_hoj_backup
    restore_database_backup

    # 重新构建并启动
    log_info "构建镜像并启动容器..."
    # 迁移由脚本统一顺序执行，禁用 compose 中的 mysql-checker，避免并发 DDL。
    $DOCKER_COMPOSE up -d --build --scale hoj-mysql-checker=0

    # 还原步骤会重建 nacos schema 且 config_info 为空，后端 ConfigVO 冷启动需要
    # hoj-test.yml（只存在于 Nacos）；用 .env 真实凭据回灌该配置（幂等，与后端自回写一致）。
    publish_nacos_config

    # 先补齐新版本需要的表结构（含用户在线偏好），失败时停止流程，避免重启到缺表版本。
    apply_database_migrations

    # 配置与表结构就绪后重启后端+判题机。
    $DOCKER_COMPOSE restart hoj-backend hoj-judgeserver 2>/dev/null || true

    log_info "Docker 容器启动完成!"
    echo ""
    echo "  服务端口:"
    echo "    前端:    http://localhost:$(env_get FRONTEND_PORT 8003)"
    echo "    后端:    http://localhost:$(env_get BACKEND_PORT 6688)"
    echo "    MySQL:   localhost:$(env_get MYSQL_PUBLIC_PORT 3391)"
    echo "    Redis:   localhost:$(env_get REDIS_PORT 6380)"
    echo "    Nacos:   http://localhost:$(env_get NACOS_PORT 8849)/nacos"
    echo ""
}

docker_down() {
    log_step "停止 Docker 容器..."
    cd "${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}"
    $DOCKER_COMPOSE down
    log_info "所有容器已停止"
}

# =============================================================================
# 主流程
# =============================================================================

# =============================================================================
# 交互式部署向导（无参数时进入）
# =============================================================================

# 读取一行可省略的文本值；回车=留空（交给 init 用 ${WIZ_X:-默认} 按模式取各自默认）
ask_wizard_text() {
    local prompt="$1" default="$2" var="$3"
    local input=""
    read -r -p "${prompt}（回车用默认 [${default}]）: " input
    printf -v "${var}" '%s' "$input"
}

# 读取密码（静默）；回车=留空→init 自动随机；已设值时回车保留
ask_wizard_password() {
    local prompt="$1" var="$2"
    local cur="${!var}" input=""
    if [ -n "$cur" ]; then
        read -r -s -p "${prompt}（已设置，回车保留，或输入覆盖）: " input
        echo ""
        [ -n "$input" ] && printf -v "${var}" '%s' "$input"
    else
        read -r -s -p "${prompt}（回车自动生成随机密码）: " input
        echo ""
        printf -v "${var}" '%s' "$input"
    fi
}

is_valid_ip() {
    [[ "$1" =~ ^[0-9]{1,3}(\.[0-9]{1,3}){3}$ ]]
}

select_wizard_mode() {
    echo "① 部署模式:"
    echo "   1) AllInOne（单机，全部模块本机运行）"
    echo "   2) 分布式（主部署机 + 独立判题机）"
    local choice=""
    read -r -p "   请选择 [1]: " choice
    case "${choice:-1}" in
        2) WIZ_MODE="distributed" ;;
        *) WIZ_MODE="standAlone" ;;
    esac
    log_info "部署模式: ${WIZ_MODE}"
    echo ""
}

ask_wizard_main_ip() {
    local default_ip=""
    default_ip="$(ip -4 route get 1 2>/dev/null | awk '{print $7; exit}' 2>/dev/null)"
    [ -z "$default_ip" ] && default_ip="$(hostname -I 2>/dev/null | awk '{print $1}')"
    local input=""
    read -r -p "   main IP（回车用探测值 [${default_ip}]）: " input
    WIZ_MAIN_IP="${input:-$default_ip}"
    if [ -z "$WIZ_MAIN_IP" ] || ! is_valid_ip "$WIZ_MAIN_IP"; then
        log_error "main IP 无效或为空，分布式部署需要它（判题机注册 Nacos 用）。"
        exit 1
    fi
    log_info "main IP: ${WIZ_MAIN_IP}"
    echo ""
}

ask_wizard_judge_ip() {
    local input=""
    read -r -p "   judge IP（可省略，回车留空，判题机侧后续补）: " input
    if [ -n "$input" ] && ! is_valid_ip "$input"; then
        log_error "judge IP 格式无效: ${input}"
        exit 1
    fi
    WIZ_JUDGE_IP="$input"
    [ -n "$WIZ_JUDGE_IP" ] && log_info "judge IP: ${WIZ_JUDGE_IP}"
    echo ""
}

ask_wizard_ports() {
    local fp_def bp_def mp_def rp_def np_def
    if [ "$WIZ_MODE" = "distributed" ]; then
        fp_def=8004; bp_def=6688; mp_def=3306; rp_def=6379; np_def=8848
    else
        fp_def=8003; bp_def=6688; mp_def=3391; rp_def=6380; np_def=8849
    fi
    ask_wizard_text "   前端端口" "$fp_def" WIZ_FRONTEND_PORT
    ask_wizard_text "   后端端口" "$bp_def" WIZ_BACKEND_PORT
    ask_wizard_text "   MySQL 端口" "$mp_def" WIZ_MYSQL_PUBLIC_PORT
    ask_wizard_text "   Redis 端口" "$rp_def" WIZ_REDIS_PORT
    ask_wizard_text "   Nacos 端口" "$np_def" WIZ_NACOS_PORT
    ask_wizard_text "   判题机端口" "8088" WIZ_JUDGE_SERVER_PORT
    echo ""
}

auth_value_safe() {
    [[ "$1" =~ ^[A-Za-z0-9:/._?\&=%+@-]*$ ]]
}

# 从 Casdoor conf.txt 中按「标签 : 值」行提取值；找不到时输出空串。
casdoor_conf_value() {
    local label="$1" file="$2"
    grep -F "${label}" "$file" 2>/dev/null | head -n 1 \
        | sed -E 's/^[^:]*:[[:space:]]*//' \
        | sed -E 's/[[:space:]]+$//'
}

# Casdoor 配置文件路径：默认取仓库同级的 ../dogCasdoor/conf.txt（可用 CASDOOR_CONF_FILE 覆盖）。
casdoor_conf_file() {
    printf '%s' "${CASDOOR_CONF_FILE:-${HOJ_ROOT}/../dogCasdoor/conf.txt}"
}

# 尝试从 conf.txt 读取 Casdoor 参数到 WIZ_CASDOOR_*；成功返回 0，失败（文件不存在/字段缺失）返回 1。
load_casdoor_conf() {
    local conf_file
    conf_file="$(casdoor_conf_file)"
    [ -f "$conf_file" ] || return 1

    WIZ_CASDOOR_ENDPOINT="$(casdoor_conf_value 'Casdoor 后端地址' "$conf_file")"
    WIZ_CASDOOR_ISSUER="$(casdoor_conf_value 'Casdoor Issuer' "$conf_file")"
    WIZ_CASDOOR_CLIENT_ID="$(casdoor_conf_value 'Casdoor Client ID' "$conf_file")"
    WIZ_CASDOOR_CLIENT_SECRET="$(casdoor_conf_value 'Casdoor Client Secret' "$conf_file")"
    WIZ_CASDOOR_ORGANIZATION="$(casdoor_conf_value 'Casdoor Organization' "$conf_file")"
    WIZ_CASDOOR_APPLICATION="$(casdoor_conf_value 'Casdoor Application' "$conf_file")"
    WIZ_CASDOOR_REDIRECT_URI="$(casdoor_conf_value 'OJ OAuth 回调地址' "$conf_file")"
    WIZ_CASDOOR_DOGTI_REDIRECT_URI="$(casdoor_conf_value 'dogti OAuth 回调地址' "$conf_file")"

    local key value
    for key in WIZ_CASDOOR_ENDPOINT WIZ_CASDOOR_ISSUER WIZ_CASDOOR_CLIENT_ID WIZ_CASDOOR_CLIENT_SECRET \
               WIZ_CASDOOR_ORGANIZATION WIZ_CASDOOR_APPLICATION WIZ_CASDOOR_REDIRECT_URI WIZ_CASDOOR_DOGTI_REDIRECT_URI; do
        value="${!key}"
        if [ -z "$value" ] || ! auth_value_safe "$value"; then
            log_warn "conf.txt（${conf_file}）中 ${key#WIZ_CASDOOR_} 缺失或含不安全字符，回退为手动输入。"
            return 1
        fi
    done
    return 0
}

ask_wizard_auth() {
    echo "—— 登录方式 ——"
    echo "   1) OJ 原生登录（默认，不依赖外部认证服务）"
    echo "   2) Casdoor 统一登录（Casdoor 独立部署，OJ 仅作为 OAuth 客户端）"
    local choice=""
    read -r -p "   请选择 [1]: " choice
    if [ "${choice:-1}" != "2" ]; then
        WIZ_AUTH_MODE="local"
        WIZ_CASDOOR_CLIENT_ID=""
        WIZ_CASDOOR_CLIENT_SECRET=""
        WIZ_MIGRATE_USERS="no"
        log_info "登录方式: OJ 原生登录"
        echo ""
        return
    fi

    WIZ_AUTH_MODE="casdoor"
    local frontend_port="${WIZ_FRONTEND_PORT:-$([ "$WIZ_MODE" = distributed ] && echo 8004 || echo 8003)}"

    # 优先读取 ../dogCasdoor/conf.txt，字段齐全则免手输。
    if load_casdoor_conf; then
        local conf_allow_insecure="n"
        case "${WIZ_CASDOOR_ENDPOINT:-}" in
          http://localhost:*|http://127.0.0.1:*|https://*) conf_allow_insecure="n" ;;
          http://*) conf_allow_insecure="y" ;;
        esac
        WIZ_CASDOOR_AUTO_PROVISION=false
        WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT="$([ "$conf_allow_insecure" = y ] && echo true || echo false)"
        WIZ_MIGRATE_USERS="no"
        log_info "已从 $(casdoor_conf_file) 读取 Casdoor 配置，跳过手动输入。"
        log_info "  Casdoor Issuer: ${WIZ_CASDOOR_ISSUER}（Client Secret 已隐藏；如需重新手输请删除该 conf.txt）"
        echo ""
        return
    fi

    ask_wizard_text "   Casdoor 后端地址（OJ 后端可访问）" "https://auth.example.com" WIZ_CASDOOR_ENDPOINT
    ask_wizard_text "   Casdoor Issuer（浏览器可访问）" "https://auth.example.com" WIZ_CASDOOR_ISSUER
    ask_wizard_text "   Casdoor Client ID" "broj" WIZ_CASDOOR_CLIENT_ID
    ask_wizard_password "   Casdoor Client Secret" WIZ_CASDOOR_CLIENT_SECRET
    ask_wizard_text "   Casdoor Organization" "broj" WIZ_CASDOOR_ORGANIZATION
    ask_wizard_text "   Casdoor Application" "broj" WIZ_CASDOOR_APPLICATION
    ask_wizard_text "   OJ OAuth 回调地址" "http://localhost:${frontend_port}/auth/callback" WIZ_CASDOOR_REDIRECT_URI
    ask_wizard_text "   dogti OAuth 回调地址" "http://localhost:8070/auth/callback" WIZ_CASDOOR_DOGTI_REDIRECT_URI
    local provision=""
    read -r -p "   是否允许首次登录自动创建 OJ 账号？(y/N) " provision
    case "${provision,,}" in y|yes) WIZ_CASDOOR_AUTO_PROVISION=true ;; *) WIZ_CASDOOR_AUTO_PROVISION=false ;; esac

    local allow_insecure_default="n"
    case "${WIZ_CASDOOR_ENDPOINT:-}" in
      http://localhost:*|http://127.0.0.1:*|https://*) allow_insecure_default="n" ;;
      http://*) allow_insecure_default="y" ;;
    esac
    local allow_insecure=""
    read -r -p "   后端地址为 HTTP 且非 localhost（docker 内网需放行）？(y/n，默认 ${allow_insecure_default}) " allow_insecure
    allow_insecure="${allow_insecure:-$allow_insecure_default}"
    case "${allow_insecure,,}" in y|yes) WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT=true ;; *) WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT=false ;; esac

    WIZ_CASDOOR_ENDPOINT="${WIZ_CASDOOR_ENDPOINT:-https://auth.example.com}"
    WIZ_CASDOOR_ISSUER="${WIZ_CASDOOR_ISSUER:-https://auth.example.com}"
    WIZ_CASDOOR_CLIENT_ID="${WIZ_CASDOOR_CLIENT_ID:-broj}"
    WIZ_CASDOOR_ORGANIZATION="${WIZ_CASDOOR_ORGANIZATION:-broj}"
    WIZ_CASDOOR_APPLICATION="${WIZ_CASDOOR_APPLICATION:-broj}"
    WIZ_CASDOOR_REDIRECT_URI="${WIZ_CASDOOR_REDIRECT_URI:-http://localhost:${frontend_port}/auth/callback}"
    WIZ_CASDOOR_DOGTI_REDIRECT_URI="${WIZ_CASDOOR_DOGTI_REDIRECT_URI:-http://localhost:8070/auth/callback}"
    WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT="${WIZ_CASDOOR_ALLOW_INSECURE_ENDPOINT:-false}"

    local key value
    for key in WIZ_CASDOOR_ENDPOINT WIZ_CASDOOR_ISSUER WIZ_CASDOOR_CLIENT_ID WIZ_CASDOOR_CLIENT_SECRET \
               WIZ_CASDOOR_ORGANIZATION WIZ_CASDOOR_APPLICATION WIZ_CASDOOR_REDIRECT_URI WIZ_CASDOOR_DOGTI_REDIRECT_URI; do
        value="${!key}"
        if [ -z "$value" ] || ! auth_value_safe "$value"; then
            log_error "Casdoor 配置 ${key#WIZ_} 为空或包含 .env 不安全字符。"
            exit 1
        fi
    done

    # 登录 API 确定后，询问是否把现有 OJ 账号同步到 Casdoor（身份映射），
    # 避免老账号在统一登录下报「账号尚未完成迁移，请联系管理员」。
    local migrate=""
    read -r -p "   是否将现有 OJ 账号同步到 Casdoor（防止「账号尚未完成迁移」）？(Y/n) " migrate
    migrate="${migrate:-y}"
    case "${migrate,,}" in y|yes) WIZ_MIGRATE_USERS=yes ;; *) WIZ_MIGRATE_USERS=no ;; esac

    log_info "登录方式: Casdoor 统一登录（外部独立服务）"
    echo ""
}

ask_wizard_restore_hoj() {
    local backup
    backup="$(ls -1t "${BACKUP_DIR}"/hoj_*.tar.gz 2>/dev/null | head -n 1)"
    if [ -z "$backup" ]; then
        log_info "未检测到数据卷备份（hoj_*.tar.gz），跳过。"
        WIZ_RESTORE_HOJ="no"
        echo ""
        return
    fi
    local ans=""
    read -r -p "   检测到数据卷备份 $(basename "$backup")，是否清空现有 hoj/ 的文件部分并恢复（不含数据库）？(Y/n) " ans
    ans="${ans:-y}"
    if [ "${ans,,}" = "y" ]; then
        WIZ_RESTORE_HOJ="yes"
    else
        WIZ_RESTORE_HOJ="no"
    fi
    echo ""
}

ask_wizard_restore() {
    local backup
    backup="$(find_latest_database_backup)"
    DATABASE_BACKUP_FILE="$backup"
    if [ -z "$backup" ]; then
        log_info "未检测到数据库备份，跳过。"
        WIZ_RESTORE_BACKUP="no"
        echo ""
        return
    fi
    local ans=""
    read -r -p "   检测到备份 $(basename "$backup")，是否清空现有数据并恢复？(Y/n) " ans
    ans="${ans:-y}"
    if [ "${ans,,}" = "y" ]; then
        WIZ_RESTORE_BACKUP="yes"
    else
        WIZ_RESTORE_BACKUP="no"
    fi
    echo ""
}

confirm_wizard() {
    echo "汇总确认（密码打码）:"
    echo "   部署模式: ${WIZ_MODE}"
    if [ "$WIZ_MODE" = "distributed" ]; then
        echo "   main IP:   ${WIZ_MAIN_IP}"
        echo "   judge IP:  ${WIZ_JUDGE_IP:-（待判题机侧补）}"
    fi
    echo "   MySQL 密码: ${WIZ_MYSQL_PW:+****（已设置）}${WIZ_MYSQL_PW:-（自动随机）}"
    echo "   Nacos 密码: ${WIZ_NACOS_PW:+****（已设置）}${WIZ_NACOS_PW:-（自动随机）}"
    echo "   前端端口:   ${WIZ_FRONTEND_PORT:-默认}"
    echo "   后端端口:   ${WIZ_BACKEND_PORT:-默认}"
    echo "   MySQL 端口: ${WIZ_MYSQL_PUBLIC_PORT:-默认}"
    echo "   Redis 端口: ${WIZ_REDIS_PORT:-默认}"
    echo "   Nacos 端口: ${WIZ_NACOS_PORT:-默认}"
    echo "   登录方式:     $([ "${WIZ_AUTH_MODE:-local}" = casdoor ] && echo 'Casdoor 统一登录' || echo 'OJ 原生登录')"
    if [ "${WIZ_AUTH_MODE:-local}" = casdoor ]; then
        echo "   Casdoor:     ${WIZ_CASDOOR_ISSUER}（Client Secret 已隐藏）"
        echo "   账号同步:     $([ "${WIZ_MIGRATE_USERS:-no}" = yes ] && echo '同步到 Casdoor' || echo '不同步')"
    fi
    echo "   数据卷恢复: ${WIZ_RESTORE_HOJ:-no}"
    echo "   备份恢复:   ${WIZ_RESTORE_BACKUP:-no}"
    echo ""
    local ans=""
    read -r -p "   确认开始部署？(y=确认 / n=重填 / q=退出) " ans
    case "${ans,,}" in
        y|yes|"") return 0 ;;
        q|quit) log_info "已取消。"; exit 0 ;;
        *) return 1 ;;
    esac
}

interactive_deploy() {
    echo "========================================"
    echo "  HOJ 交互式部署引导"
    echo "========================================"
    echo ""

    if [ ! -t 0 ]; then
        log_error "未检测到交互终端，无法进入部署向导。"
        log_error "  请使用 './deploy.sh deploy' 走非交互部署。"
        exit 1
    fi

    while true; do
        select_wizard_mode
        echo "—— 密码配置 ——"
        ask_wizard_password "MySQL root 密码" WIZ_MYSQL_PW
        ask_wizard_password "Nacos 密码" WIZ_NACOS_PW
        if [ "$WIZ_MODE" = "distributed" ]; then
            echo "—— 跨机 IP 配置 ——"
            ask_wizard_main_ip
            ask_wizard_judge_ip
        fi
        echo "—— 对外端口配置 ——"
        ask_wizard_ports
        ask_wizard_auth
        echo "—— 数据卷/数据库备份恢复 ——"
        ask_wizard_restore_hoj
        ask_wizard_restore
        if confirm_wizard; then break; fi
        echo "重新填写..."; echo ""
    done

    if [ "$WIZ_MODE" = "distributed" ]; then
        DEPLOY_ENV_DIR="distributed/main"
    else
        DEPLOY_ENV_DIR="standAlone"
    fi
    do_full_deploy

    if [ "$WIZ_MODE" = "distributed" ]; then
        echo ""
        echo "  ⚠ 分布式部署提示："
        echo "    判题机配置已生成: ${MYHOJ_DEPLOY_DIR}/distributed/judgeserver/"
        echo "    请将其拷贝到判题机，编辑 .env 补 JUDGE_SERVER_IP / NACOS_HOST，"
        echo "    然后在判题机执行: cd distributed/judgeserver && docker compose up -d --build"
    fi
}

# 将现有 OJ 账号同步到 Casdoor（身份映射），防止统一登录时提示「账号尚未完成迁移」。
# 仅在向导选择 Casdoor 且确认同步时执行；幂等/可续跑，失败不阻断部署。
migrate_users_to_casdoor() {
    [ "${WIZ_AUTH_MODE:-local}" = "casdoor" ] || return 0
    [ "${WIZ_MIGRATE_USERS:-no}" = "yes" ] || return 0

    local migrate_script="${HOJ_ROOT}/../dogCasdoor/scripts/migrate.py"
    if [ ! -f "$migrate_script" ]; then
        log_warn "未找到账号迁移脚本 ${migrate_script}，跳过账号同步。"
        return 0
    fi
    if ! command -v python3 >/dev/null 2>&1; then
        log_warn "未找到 python3，跳过账号同步（可稍后手动运行 ${migrate_script} --apply）。"
        return 0
    fi

    local mysql_container="${MYSQL_CONTAINER_NAME:-hoj-mysql}"
    if ! docker ps --format '{{.Names}}' | grep -qx "${mysql_container}"; then
        log_warn "MySQL 容器 ${mysql_container} 未运行，跳过账号同步。"
        return 0
    fi

    # migrate.py 运行在宿主机，只接受 localhost 端点；用浏览器可访问的 Issuer 作为迁移目标。
    local endpoint="${WIZ_CASDOOR_ISSUER:-${WIZ_CASDOOR_ENDPOINT:-}}"
    local endpoint_host="${endpoint#*://}"
    endpoint_host="${endpoint_host%%/*}"
    endpoint_host="${endpoint_host%%:*}"
    case "${endpoint_host}" in
        localhost|127.0.0.1) ;;
        *)
            log_warn "Casdoor 端点「${endpoint}」非本地地址，自动账号迁移仅支持本地 Casdoor，已跳过。"
            log_warn "  请手动执行: python3 ${migrate_script} --container ${mysql_container} --credentials <凭据JSON> --apply"
            return 0
            ;;
    esac

    # 等待 MySQL 就绪，避免容器刚起时迁移脚本连不上。
    local attempt
    for attempt in $(seq 1 30); do
        if docker exec "${mysql_container}" sh -c 'mysqladmin ping -h localhost -u root -p"$MYSQL_ROOT_PASSWORD" --silent' >/dev/null 2>&1; then
            break
        fi
        sleep 2
    done

    local creds_file
    creds_file="$(mktemp /tmp/casdoor-migrate-creds.XXXXXX.json)"
    # 凭据只写临时文件（mktemp 已设 600），结束即删，不打印到日志。
    cat > "${creds_file}" <<EOF
{
  "endpoint": "${endpoint}",
  "clientId": "${WIZ_CASDOOR_CLIENT_ID}",
  "clientSecret": "${WIZ_CASDOOR_CLIENT_SECRET}",
  "organization": "${WIZ_CASDOOR_ORGANIZATION:-broj}"
}
EOF

    log_step "同步现有 OJ 账号到 Casdoor（身份映射）..."
    if python3 "$migrate_script" --container "$mysql_container" --credentials "$creds_file" --apply; then
        log_info "账号同步完成，已有账号可直接用 Casdoor 统一登录。"
    else
        log_warn "账号同步未完成；迁移脚本幂等可续跑，请稍后重试或按上方提示手动执行。"
        log_warn "  未迁移的账号登录时仍会提示「账号尚未完成迁移，请联系管理员」。"
    fi
    rm -f "${creds_file}"
}

# 完整部署流程（向导与 deploy 命令共用）
do_full_deploy() {
    echo "========================================"
    echo "  HOJ 一键部署"
    echo "  目标: ${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}"
    echo "========================================"
    echo ""

    # 1. 构建
    check_environment
    build_backend
    build_frontend

    # 2. 初始化目录（如不存在）
    if [ ! -d "${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}" ]; then
        log_warn "myhoj-deploy 目录未初始化，正在创建..."
        init_deploy_dir
    fi

    # 交互向导可切换已有部署的认证模式；非交互命令保持现有 .env 不变。
    apply_wizard_auth_config

    # 3. 同步产物
    sync_artifacts

    # 4. 启动容器
    docker_up

    # 5. 选择 Casdoor 统一登录时，把现有 OJ 账号同步到 Casdoor（防「账号尚未完成迁移」）。
    migrate_users_to_casdoor

    echo ""
    echo "========================================"
    echo "  🎉 部署完成! 访问 http://localhost:$(env_get FRONTEND_PORT 8003)"
    echo "========================================"
}

# 非交互部署：供 CI / agent 使用，全程不读 stdin。
# 默认不还原备份、不迁移用户；需要时显式传 WIZ_RESTORE_HOJ=yes / WIZ_RESTORE_DB=yes。
auto_deploy() {
    echo "========================================"
    echo "  HOJ 自动部署（非交互）"
    echo "  目标: ${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}"
    echo "========================================"
    echo ""

    : "${WIZ_RESTORE_HOJ:=no}"
    : "${WIZ_RESTORE_DB:=no}"
    export WIZ_RESTORE_HOJ WIZ_RESTORE_DB
    log_info "非交互模式：备份还原=${WIZ_RESTORE_HOJ}/${WIZ_RESTORE_DB}（默认 no），账号迁移已跳过"

    # 1. 环境检查 + 构建（ensure_jdk25 会在 build_backend 内自动切换 JDK 25）
    check_environment
    build_backend
    build_frontend

    # 2. 目录不存在时初始化（与 do_full_deploy 一致）
    if [ ! -d "${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}" ]; then
        log_warn "myhoj-deploy 目录未初始化，正在创建..."
        init_deploy_dir
    fi

    # 3. 同步产物 → 4. 启动容器（含 Nacos 配置重发与表结构迁移）
    sync_artifacts
    docker_up

    echo ""
    echo "========================================"
    echo "  🎉 自动部署完成! 访问 http://localhost:$(env_get FRONTEND_PORT 8003)"
    echo "========================================"
}

show_usage() {
    echo "用法: $0 [命令]"
    echo ""
    echo "命令:"
    echo "  (无参数)    进入交互式部署引导（选模式/密码/IP/端口/备份恢复）"
    echo "  build       仅构建后端 JAR 和前端 dist"
    echo "  init        初始化 myhoj-deploy 目录结构（首次部署时使用）"
    echo "  init --force  强制重新初始化（清空已有数据目录 hoj/）"
    echo "  sync        仅同步构建产物到 myhoj-deploy（需先 build）"
    echo "  migrate     仅应用数据库表结构增量（幂等，不还原、不重启）"
    echo "  up          仅启动 Docker 容器"
    echo "  down        仅停止 Docker 容器"
    echo "  deploy      完整流程: build → init(如需) → sync → up"
    echo "  auto        非交互一键部署: build → sync → up（不读 stdin，默认不还原备份/不迁移用户）"
    echo "  restart     重启容器（down + up，含重新构建）"
    echo "  status      查看容器运行状态"
    echo "  judgeserver 仅热替换 JudgeServer JAR 到运行中的容器（无需重建镜像）"
    echo ""
    echo "环境变量:"
    echo "  MYHOJ_DEPLOY_DIR    myhoj-deploy 目录路径（默认: ../myhoj-deploy）"
    echo "  BACKEND_JAR_NAME    后端 JAR 文件名（默认: hoj-backend-4.6.jar）"
    echo "  MYSQL_CONTAINER_NAME 迁移目标容器（默认: hoj-mysql）"
    echo "  CASDOOR_CONF_FILE   Casdoor 配置文件（默认: ../dogCasdoor/conf.txt，存在则免手输）"
    echo ""
    echo "数据库备份恢复:"
    echo "  backup/ 支持 hoj_*.sql 和 hoj_*_mysql_*.zip（ZIP 内仅一个非空 SQL，可带目录）。"
    echo "  按文件名中的日期/时间选择最新备份，恢复需要 python3，清库前校验 ZIP。"
    echo "  ./deploy.sh up 或部署向导中确认数据库恢复；无终端默认不恢复。"
    echo ""
}

show_status() {
    cd "${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR:-standAlone}" 2>/dev/null || return
    echo "========== Docker 容器状态 =========="
    $DOCKER_COMPOSE ps 2>/dev/null || echo "无法获取容器状态"
    echo ""
    echo "========== 端口监听 =========="
    ss -tlnp 2>/dev/null | grep -E '6688|8003|3391|6380|8849' || echo "无相关端口监听"
}

# ---- 命令分发 ----
# 无参数：进入交互式部署向导
if [ $# -eq 0 ]; then
    interactive_deploy
    exit 0
fi

COMMAND="$1"

case "$COMMAND" in
    build)
        check_environment
        build_backend
        build_frontend
        log_info "构建完成! 接下来可运行 './deploy.sh sync' 同步到 myhoj-deploy"
        ;;
    init)
        init_deploy_dir "$2"
        ;;
    sync)
        sync_artifacts
        ;;
    migrate)
        apply_database_migrations
        ;;
    up)
        docker_up
        ;;
    down)
        docker_down
        ;;
    restart)
        docker_down
        docker_up
        ;;
    status)
        show_status
        ;;
    judgeserver)
        deploy_judgeserver
        ;;
    deploy)
        do_full_deploy
        ;;
    auto)
        auto_deploy
        ;;
    *)
        echo "未知命令: $COMMAND"
        show_usage
        exit 1
        ;;
esac
