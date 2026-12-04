"""Exercise the migrate CLI with a Docker stub; never connect to a real database."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class MigrationTests(unittest.TestCase):
    def run_migrate(self, fail=False):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            docker = root / "docker"
            docker.write_text('''#!/bin/bash
printf '%s\\n' "$*" >> "$MIGRATION_TEST_LOG"
if [ "$1 $2 $3" = "compose version " ]; then exit 0; fi
if [ "$1 $2" = "compose version" ]; then exit 0; fi
if [ "$1 $2" = "exec -i" ]; then
    cat >> "$MIGRATION_TEST_SQL"
    if [ "$MIGRATION_TEST_FAIL" = 1 ]; then exit 42; fi
    exit 0
fi
if [ "$1" = "exec" ] && [[ "$*" == *mysqladmin* ]]; then exit 0; fi
exit 99
''')
            docker.chmod(0o755)
            env = dict(os.environ, PATH=f"{root}:{os.environ['PATH']}",
                       MYSQL_CONTAINER_NAME="presence-test-only",
                       MIGRATION_TEST_LOG=str(root / "calls"),
                       MIGRATION_TEST_SQL=str(root / "sql"),
                       MIGRATION_TEST_FAIL="1" if fail else "0")
            result = subprocess.run(["bash", str(ROOT / "deploy.sh"), "migrate"],
                                    env=env, text=True, capture_output=True)
            return result, (root / "calls").read_text(), (root / "sql").read_text()

    def test_migrate_applies_presence_without_restart_or_restore(self):
        result, calls, sql = self.run_migrate()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("CREATE TABLE IF NOT EXISTS user_presence_setting", sql)
        self.assertEqual(calls.count("exec -i presence-test-only"), 4)
        self.assertNotIn("compose down", calls)
        self.assertNotIn("compose up", calls)
        self.assertNotIn("restart", calls)
        self.assertNotIn("DROP DATABASE", sql.upper())
        self.assertIn('"$MYSQL_ROOT_PASSWORD"', calls)

    def test_sql_failure_stops_before_later_migrations(self):
        result, calls, _ = self.run_migrate(fail=True)
        self.assertEqual(result.returncode, 42)
        self.assertEqual(calls.count("exec -i presence-test-only"), 1)
        self.assertNotIn("hoj-presence-update.sql 已应用", result.stdout)


if __name__ == "__main__":
    unittest.main()
