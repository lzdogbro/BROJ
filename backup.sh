#!/bin/bash
# =============================================================================
# HOJ (Hcode Online Judge) Backup Script
# 将 MySQL 数据库（SQL dump）与数据卷（file/testcase/judge/log）备份到 backup/，
# 生成的文件名与既有备份一致，可直接供 deploy.sh 的还原流程识别与恢复：
#   - 数据库: hoj_YYYY-MM-DD_HH-MM-SS_mysql_data_XXXXX.sql.zip
#   - 数据卷: hoj_YYYY-MM-DD_HH-MM-SS_XXXXX.tar.gz
#
# 用法:
#   ./backup.sh                        # 备份数据库 + 数据卷（默认不含 data/）
#   ./backup.sh --db-only              # 仅备份数据库
#   ./backup.sh --volume-only          # 仅备份数据卷
#   ./backup.sh --include-data         # 数据卷连同 MySQL/Redis 的 data/ 一并打包
#   ./backup.sh --out /path/to/backup  # 指定备份输出目录（默认 ./backup）
#   ./backup.sh --deploy-dir /path     # 指定 myhoj-deploy 目录（默认 ../myhoj-deploy）
#
# 环境变量:
#   MYSQL_ROOT_PASSWORD    MySQL root 密码（未设置时从部署 .env 读取，缺省 hoj123456）
#   MYSQL_CONTAINER        MySQL 容器名（默认 hoj-mysql）
#   MYSQL_DATABASE         数据库名（默认 hoj）
#   DEPLOY_ENV_DIR         读取 .env 的部署模式目录（默认 standAlone）
# =============================================================================

set -euo pipefail

# ---- 颜色输出 ----
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

log_info()  { echo -e "${GREEN}[INFO]${NC}  $1"; }
log_warn()  { echo -e "${YELLOW}[WARN]${NC}  $1"; }
log_error() { echo -e "${RED}[ERROR]${NC} $1"; }
log_step()  { echo -e "${CYAN}[STEP]${NC}  $1"; }

# ---- 路径配置（与 deploy.sh 保持一致）----
HOJ_ROOT="$(cd "$(dirname "$0")" && pwd)"
MYHOJ_DEPLOY_DIR="${MYHOJ_DEPLOY_DIR:-${HOJ_ROOT}/../myhoj-deploy}"
BACKUP_DIR="${BACKUP_DIR:-${HOJ_ROOT}/backup}"
DEPLOY_ENV_DIR="${DEPLOY_ENV_DIR:-standAlone}"

# ---- MySQL 配置 ----
MYSQL_CONTAINER="${MYSQL_CONTAINER:-hoj-mysql}"
MYSQL_DATABASE="${MYSQL_DATABASE:-hoj}"

# ---- 行为开关 ----
DO_DATABASE=1
DO_VOLUME=1
INCLUDE_DATA=0

# 生成 5 位随机字母数字后缀（与既有备份的 XXXXX 一致）
random_suffix() {
    if command -v openssl >/dev/null 2>&1; then
        openssl rand -base64 12 2>/dev/null | tr -dc 'a-zA-Z0-9' | head -c 5
    else
        LC_ALL=C tr -dc 'a-zA-Z0-9' </dev/urandom | head -c 5
    fi
}

# 读取 MySQL root 密码：优先环境变量，其次部署 .env，最后回退 compose 默认值。
# 只返回密码本身，绝不回显到日志。
mysql_password() {
    if [ -n "${MYSQL_ROOT_PASSWORD:-}" ]; then
        printf '%s' "$MYSQL_ROOT_PASSWORD"
        return 0
    fi
    local env_file="${MYHOJ_DEPLOY_DIR}/${DEPLOY_ENV_DIR}/.env"
    local pw=""
    if [ -f "$env_file" ]; then
        pw="$(sed -n 's/^[[:space:]]*MYSQL_ROOT_PASSWORD[[:space:]]*=[[:space:]]*//p' "$env_file" | head -n 1)"
        pw="${pw%\"}"; pw="${pw#\"}"
        pw="${pw%\'}"; pw="${pw#\'}"
    fi
    printf '%s' "${pw:-hoj123456}"
}

# ---- 备份数据库 ----
backup_database() {
    if ! docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "$MYSQL_CONTAINER"; then
        log_error "MySQL 容器未运行: ${MYSQL_CONTAINER}（请先 ./deploy.sh up）"
        return 1
    fi

    local ts rand sql_basename sql_path zip_path
    ts="$(date +%Y-%m-%d_%H-%M-%S)"
    rand="$(random_suffix)"
    sql_basename="hoj_${ts}_mysql_data_${rand}.sql"
    sql_path="${WORKDIR}/${sql_basename}"
    zip_path="${sql_basename}.zip"

    log_step "备份数据库 ${MYSQL_DATABASE} → ${sql_basename}.zip"

    # MYSQL_PWD 通过环境变量传入容器，避免密码出现在 mysqldump 命令行参数里。
    # dump 为单库导出（无 CREATE DATABASE / USE），与 deploy.sh 还原的种子前缀约定一致。
    local MYSQL_PWD
    MYSQL_PWD="$(mysql_password)"
    docker exec -e MYSQL_PWD="$MYSQL_PWD" "$MYSQL_CONTAINER" \
        mysqldump -h localhost -u root \
        --default-character-set=utf8mb4 \
        --single-transaction \
        --routines --events --triggers \
        --set-gtid-purged=OFF \
        --column-statistics=0 \
        "$MYSQL_DATABASE" > "$sql_path"

    if [ ! -s "$sql_path" ]; then
        log_error "数据库导出为空，终止"
        return 1
    fi

    # 压成 ZIP（包内仅一个 SQL），ZIP 内成员名即 SQL 文件名。
    ( cd "$WORKDIR" && zip -q -9 "$zip_path" "$sql_basename" )
    mv -f "${WORKDIR}/${zip_path}" "${BACKUP_DIR}/${zip_path}"

    log_info "数据库备份完成: ${BACKUP_DIR}/${zip_path} ($(du -h "${BACKUP_DIR}/${zip_path}" | cut -f1))"
}

# ---- 备份数据卷 ----
backup_volume() {
    local volume_dir="${MYHOJ_DEPLOY_DIR}/hoj"
    if [ ! -d "$volume_dir" ]; then
        log_error "数据卷目录不存在: ${volume_dir}"
        return 1
    fi

    local ts rand vol_name vol_path
    ts="$(date +%Y-%m-%d_%H-%M-%S)"
    rand="$(random_suffix)"
    vol_name="hoj_${ts}_${rand}.tar.gz"
    vol_path="${WORKDIR}/${vol_name}"

    if [ "$INCLUDE_DATA" = "1" ]; then
        log_step "备份数据卷（含 data/）→ ${vol_name}"
        # 顶层为 hoj/，解到 myhoj-deploy 根即可落回原位置。
        tar -czf "$vol_path" -C "$MYHOJ_DEPLOY_DIR" hoj
    else
        log_step "备份数据卷（file/testcase/judge/log，不含 data/）→ ${vol_name}"
        # data/ 是 MySQL/Redis 运行时数据，数据库已由 SQL dump 单独备份，
        # 且 deploy.sh 还原时会排除 hoj/data，故默认不打入，避免冗余与一致性风险。
        tar -czf "$vol_path" -C "$MYHOJ_DEPLOY_DIR" --exclude='hoj/data' hoj
    fi

    mv -f "$vol_path" "${BACKUP_DIR}/${vol_name}"

    log_info "数据卷备份完成: ${BACKUP_DIR}/${vol_name} ($(du -h "${BACKUP_DIR}/${vol_name}" | cut -f1))"
}

# ---- 用法 ----
usage() {
    cat <<EOF
用法: $0 [选项]

选项:
  --db-only         仅备份数据库（SQL dump → .sql.zip）
  --volume-only     仅备份数据卷（file/testcase/judge/log → .tar.gz）
  --include-data    数据卷连同 MySQL/Redis 的 data/ 一并打包（默认排除）
  --out <dir>       备份输出目录（默认: ${BACKUP_DIR}）
  --deploy-dir <d>  myhoj-deploy 目录（默认: ${MYHOJ_DEPLOY_DIR}）
  --env-dir <d>     读取 .env 的部署模式目录（默认: standAlone）
  -h, --help        显示帮助

环境变量:
  MYSQL_ROOT_PASSWORD   MySQL root 密码（缺省从 .env 读取，再回退 hoj123456）
  MYSQL_CONTAINER       MySQL 容器名（默认 hoj-mysql）
  MYSQL_DATABASE        数据库名（默认 hoj）
EOF
}

# ---- 参数解析 ----
while [ $# -gt 0 ]; do
    case "$1" in
        --db-only)     DO_VOLUME=0 ;;
        --volume-only) DO_DATABASE=0 ;;
        --include-data) INCLUDE_DATA=1 ;;
        --out)         BACKUP_DIR="${2:?--out 需要一个目录参数}"; shift ;;
        --deploy-dir)  MYHOJ_DEPLOY_DIR="${2:?--deploy-dir 需要一个目录参数}"; shift ;;
        --env-dir)     DEPLOY_ENV_DIR="${2:?--env-dir 需要一个目录参数}"; shift ;;
        -h|--help)     usage; exit 0 ;;
        *)             log_error "未知参数: $1"; usage; exit 1 ;;
    esac
    shift
done

# ---- 主流程 ----
mkdir -p "$BACKUP_DIR"
# 临时工作目录放在 backup/ 内（点前缀目录不会被还原流程的 hoj_* 通配匹配），
# 产物生成完成后以 mv 原子落盘到 backup/，避免还原读到写了一半的文件。
WORKDIR="$(mktemp -d "${BACKUP_DIR}/.hoj-backup.XXXXXX")"
trap 'rm -rf "$WORKDIR"' EXIT

log_info "备份输出目录: ${BACKUP_DIR}"
log_info "数据卷目录:    ${MYHOJ_DEPLOY_DIR}/hoj"

if [ "$DO_DATABASE" = "1" ]; then
    backup_database
fi

if [ "$DO_VOLUME" = "1" ]; then
    backup_volume
fi

log_info "全部备份完成。可用 './deploy.sh up' 或部署向导选择恢复。"
