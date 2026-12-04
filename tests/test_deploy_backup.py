"""Backup selection/preparation tests; all Docker calls are replaced with stubs.

Run: python3 -m unittest discover -s tests -p 'test_deploy_backup.py'
"""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
import zipfile


SCRIPT = (Path(__file__).resolve().parents[1] / "deploy.sh").read_text()


def function(name):
    start = SCRIPT.index(f"{name}() {{")
    return SCRIPT[start:SCRIPT.index("\n}\n", start) + 3]


FUNCTIONS = "\n".join(function(name) for name in (
    "find_latest_database_backup", "prepare_database_seed",
    "restore_database_backup", "ask_wizard_restore",
))
PREFIX = b"CREATE DATABASE IF NOT EXISTS `hoj` DEFAULT CHARACTER SET utf8mb4;\nUSE `hoj`;\n"


class BackupTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory(prefix="hoj backup test ")
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.backup = self.root / "backup"
        self.backup.mkdir()
        self.deploy = self.root / "deploy"
        self.seed = self.deploy / "src/mysql/hoj.sql"
        self.seed.parent.mkdir(parents=True)
        self.seed.write_bytes(b"previous seed")

    def run_shell(self, command, *args, input=None):
        prelude = '''
set -e
BACKUP_DIR="$1"
MYHOJ_DEPLOY_DIR="$2"
shift 2
log_info() { :; }
log_warn() { :; }
log_step() { :; }
log_error() { printf '%s\\n' "$1" >&2; }
env_get() { printf 'test-value'; }
docker() { printf 'DOCKER_CALLED\\n' >&2; return 99; }
'''
        return subprocess.run(
            ["bash", "-c", prelude + FUNCTIONS + "\n" + command,
             "backup-test", str(self.backup), str(self.deploy), *map(str, args)],
            input=input, capture_output=True, text=True,
            env={key: value for key, value in os.environ.items()
                 if key not in ("WIZ_RESTORE_BACKUP", "DATABASE_BACKUP_FILE")},
        )

    def archive(self, name="hoj_2026-09-21_15-10-28_mysql_data.sql.zip", members=None):
        path = self.backup / name
        with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as archive:
            for member, content in (members or {"www/backup/database/hoj/hoj.sql": b"SELECT 1;\n"}).items():
                archive.writestr(member, content)
        return path

    def test_latest_uses_backup_timestamp_not_upload_time(self):
        old = self.backup / "hoj_2026-09-20_23-59-59_mysql_data.sql"
        old.touch()
        latest = self.archive()
        os.utime(old, (2000000000, 2000000000))
        os.utime(latest, (1, 1))
        (self.backup / "unrelated.zip").touch()
        (self.backup / "hoj_2099-01-01_00-00-00_files.zip").touch()
        result = self.run_shell("find_latest_database_backup")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout.strip(), str(latest))
        newer_sql = self.backup / "hoj_2026-09-22_01-00-00_mysql_data.sql"
        newer_sql.touch()
        self.assertEqual(self.run_shell("find_latest_database_backup").stdout.strip(), str(newer_sql))

    def test_same_timestamp_prefers_zip_to_unpacked_copy(self):
        archive = self.archive()
        archive.with_suffix("").touch()
        self.assertEqual(self.run_shell("find_latest_database_backup").stdout.strip(), str(archive))

    def test_legacy_date_only_and_hyphenated_sql(self):
        (self.backup / "hoj_2026-09-21.sql").touch()
        latest = self.backup / "hoj_2026-09-21-12-30-00.sql"
        latest.touch()
        self.assertEqual(self.run_shell("find_latest_database_backup").stdout.strip(), str(latest))

    def test_no_backup_is_successful_noop(self):
        result = self.run_shell("find_latest_database_backup; restore_database_backup")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout, "")
        self.assertNotIn("DOCKER_CALLED", result.stderr)

    def test_nested_zip_produces_only_seed(self):
        result = self.run_shell('prepare_database_seed "$1" "$2"', self.archive(), self.seed)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.seed.read_bytes(), PREFIX + b"SELECT 1;\n")
        self.assertEqual(self.seed.stat().st_mode & 0o777, 0o644)
        self.assertFalse((self.deploy / "www").exists())
        self.assertFalse(list(self.seed.parent.glob(".hoj-restore-*")))

    def test_plain_sql_preserved_byte_for_byte(self):
        sql = self.backup / "hoj_2026-09-20.sql"
        payload = b"-- utf8 / binary dump\nSELECT '\xe9\xb2\xb8';\r\n"
        sql.write_bytes(payload)
        result = self.run_shell('prepare_database_seed "$1" "$2"', sql, self.seed)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.seed.read_bytes(), PREFIX + payload)

    def test_invalid_zip_does_not_replace_seed_or_call_docker(self):
        invalid_members = ({"readme.txt": b"no SQL"}, {"a.sql": b""},
                           {"a.sql": b"SELECT 1;", "b.sql": b"SELECT 2;"})
        for members in invalid_members:
            with self.subTest(members=list(members)):
                self.archive(members=members)
                result = self.run_shell('WIZ_RESTORE_BACKUP=yes; restore_database_backup')
                self.assertNotEqual(result.returncode, 0)
                self.assertNotIn("DOCKER_CALLED", result.stderr)
                self.assertEqual(self.seed.read_bytes(), b"previous seed")

    def test_corrupt_latest_does_not_fall_back_to_old_sql(self):
        (self.backup / "hoj_2026-09-20.sql").write_bytes(b"SELECT 1;")
        archive = self.archive()
        archive.write_bytes(archive.read_bytes()[:30])
        result = self.run_shell('WIZ_RESTORE_BACKUP=yes; restore_database_backup')
        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn("DOCKER_CALLED", result.stderr)
        self.assertEqual(self.seed.read_bytes(), b"previous seed")

    def test_empty_sql_rejected(self):
        sql = self.backup / "hoj_2026-09-20.sql"
        sql.touch()
        result = self.run_shell('prepare_database_seed "$1" "$2"', sql, self.seed)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(self.seed.read_bytes(), b"previous seed")

    def test_crc_mismatch_is_rejected(self):
        archive = self.backup / "hoj_2026-09-21_15-10-28_mysql_data.zip"
        with zipfile.ZipFile(archive, "w", zipfile.ZIP_STORED) as output:
            output.writestr("nested/hoj.sql", b"SELECT 123456;")
        archive.write_bytes(archive.read_bytes().replace(b"SELECT 123456;", b"SELECT 654321;"))
        result = self.run_shell('prepare_database_seed "$1" "$2"', archive, self.seed)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(self.seed.read_bytes(), b"previous seed")

    def test_directory_cleanup_failure_stops_before_import(self):
        self.archive()
        (self.deploy / "hoj/data/mysql/data").mkdir(parents=True)
        marker = self.root / "docker-calls"
        result = self.run_shell('''
marker="$1"
docker() {
    if [ "$1" = run ] && [ "$2" = --rm ] && [ "$3" = --entrypoint ]; then
        printf 'nacos-schema\\n' >> "$marker"
        printf 'CREATE TABLE config_info (id INT);\\n'
    elif [ "$1" = run ] && [ "$2" = --rm ] && [ "$3" = --user ]; then
        printf 'cleanup-failed\\n' >> "$marker"
        return 1
    else
        printf 'unexpected-import\\n' >> "$marker"
        return 99
    fi
}
WIZ_RESTORE_BACKUP=yes
restore_database_backup
''', marker)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(marker.read_text(), "nacos-schema\ncleanup-failed\n")

    def test_without_confirmation_does_not_restore(self):
        self.archive()
        for command in ("restore_database_backup", "WIZ_RESTORE_BACKUP=no; restore_database_backup"):
            result = self.run_shell(command)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertNotIn("DOCKER_CALLED", result.stderr)
            self.assertEqual(self.seed.read_bytes(), b"previous seed")

    def test_wizard_keeps_confirmed_backup(self):
        archive = self.archive()
        result = self.run_shell('''
ask_wizard_restore
find_latest_database_backup() { printf '/unexpected-new-backup.zip'; }
prepare_database_seed() { printf 'SELECTED=%s\\n' "$1"; return 1; }
restore_database_backup
''', input="y\n")
        self.assertIn("SELECTED=" + str(archive), result.stdout)
        self.assertNotIn("unexpected-new-backup", result.stdout)
        self.assertNotIn("DOCKER_CALLED", result.stderr)


if __name__ == "__main__":
    unittest.main()
