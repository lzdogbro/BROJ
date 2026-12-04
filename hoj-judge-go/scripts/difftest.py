#!/usr/bin/env python3
"""Java / Go 判题机逐字段对拍。

用法（在 ubt 上跑）：
    python3 scripts/difftest.py

前提：
  - Java 判题机在 8088，Go 判题机在 18088（/tmp/judge-go，token 见 JUDGE_TOKEN）
  - 数据库口令从 hoj-backend 容器环境读取，Java token 从 Nacos 读取，均不打印
  - 只对拍、不改业务代码；测试结束会删除自己插入的 judge / judge_case 行

比较字段：
  - judge: status / score / error_message 精确；time ≤150ms、memory ≤8MB 容差
  - judge_case: seq / status / score / input_data / user_output 精确；
                time ≤250ms、memory ≤8MB 容差
  - case_id / group_num / mode 精确（来自 info 文件）

注意：脚本会临时插入提交记录，仅在测试实例上使用。
"""
import json
import os
import shlex
import subprocess
import sys

GO_URL_PORT = 18088
JAVA_URL_PORT = 8088
GO_TOKEN = os.environ.get("JUDGE_TOKEN", "test-token")

TIME_TOL_JUDGE = 150
TIME_TOL_CASE = 250
MEM_TOL_KB = 8192


def sh(cmd, inp=None):
    r = subprocess.run(cmd, shell=True, input=inp, capture_output=True, text=True)
    return r.returncode, r.stdout.strip(), r.stderr.strip()


def db_password():
    pw = os.environ.get("JUDGE_DB_PASSWORD")
    if pw:
        return pw
    _, out, _ = sh(
        """docker inspect hoj-backend --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^MYSQL_ROOT_PASSWORD=//p'"""
    )
    return out.strip()


PW = db_password()
assert PW, "未取到数据库口令"


def mysql(db, sql, raw=False):
    flag = "--raw " if raw else ""
    rc, out, err = sh(
        "docker exec -i hoj-mysql mysql -uroot -p" + shlex.quote(PW) + " " + flag + db + " -N -e " + shlex.quote(sql))
    if rc != 0:
        raise RuntimeError(err[:300])
    return out


def java_token():
    content = mysql("nacos", "SELECT content FROM config_info WHERE data_id='hoj-prod.yml';", raw=True)
    in_judge = False
    for line in content.splitlines():
        s = line.strip()
        if s.startswith("judge:"):
            in_judge = True
            continue
        if in_judge and s.startswith("token:"):
            return s.split("token:", 1)[1].strip().strip('"').strip("'")
    raise RuntimeError("未找到 Java token")


def post(port, token, sid, pid, lang, code, uid, uname):
    payload = json.dumps({"token": token, "judge": {
        "submitId": sid, "pid": pid, "uid": uid, "username": uname,
        "language": lang, "code": code, "displayPid": "x", "cid": 0, "aid": 0}})
    script = ("import json,urllib.request;"
              "p=json.loads(" + repr(payload) + ");d=json.dumps(p).encode();"
              f"r=urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:{port}/judge',d,"
              "{'Content-Type':'application/json'}),timeout=300);"
              "print(json.loads(r.read().decode())['status'])")
    rc, out, err = sh("docker exec -e PYTHONIOENCODING=utf-8 hoj-judgeserver python3 -c " + shlex.quote(script))
    return out or ("ERR:" + err[-120:])


def unhex(v):
    if v == "NULL":
        return None
    return bytes.fromhex(v).decode("utf-8", "replace")


def fetch(sid):
    j = mysql("hoj", "SELECT status,time,memory,IFNULL(score,'NULL'),IFNULL(HEX(error_message),'NULL') "
                     "FROM judge WHERE submit_id={};".format(sid)).split("\t")
    rows = []
    out = mysql("hoj", "SELECT seq,status,time,memory,IFNULL(score,'NULL'),IFNULL(HEX(user_output),'NULL'),"
                       "IFNULL(input_data,'NULL'),IFNULL(case_id,'NULL'),IFNULL(group_num,'NULL'),IFNULL(mode,'NULL') "
                       "FROM judge_case WHERE submit_id={} ORDER BY seq;".format(sid))
    for line in out.splitlines():
        rows.append(line.split("\t"))
    return j, rows


def cmp_int(a, b, tol):
    try:
        return abs(int(a) - int(b)) <= tol
    except ValueError:
        return a == b


def diff_judge(a, b):
    d = []
    if a[0] != b[0]:
        d.append("status {}≠{}".format(a[0], b[0]))
    if a[3] != b[3]:
        d.append("score {}≠{}".format(a[3], b[3]))
    if unhex(a[4]) != unhex(b[4]):
        d.append("error_message")
    if not cmp_int(a[1], b[1], TIME_TOL_JUDGE):
        d.append("time {}≠{}".format(a[1], b[1]))
    if not cmp_int(a[2], b[2], MEM_TOL_KB):
        d.append("memory {}≠{}".format(a[2], b[2]))
    return d


def diff_case(a, b):
    d = []
    if a[0] != b[0]:
        d.append("seq")
    if a[1] != b[1]:
        d.append("status {}≠{}".format(a[1], b[1]))
    if a[4] != b[4]:
        d.append("score {}≠{}".format(a[4], b[4]))
    if unhex(a[5]) != unhex(b[5]):
        d.append("user_output")
    if a[6] != b[6]:
        d.append("input_data {}≠{}".format(a[6], b[6]))
    if a[7] != b[7]:
        d.append("case_id {}≠{}".format(a[7], b[7]))
    if a[8] != b[8]:
        d.append("group_num {}≠{}".format(a[8], b[8]))
    if a[9] != b[9]:
        d.append("mode {}≠{}".format(a[9], b[9]))
    if not cmp_int(a[2], b[2], TIME_TOL_CASE):
        d.append("time {}≠{}".format(a[2], b[2]))
    if not cmp_int(a[3], b[3], MEM_TOL_KB):
        d.append("memory {}≠{}".format(a[3], b[3]))
    return d


PY_1_5S = """import time
t=time.monotonic()
s=0
while time.monotonic()-t < 1.5:
    s+=1
print(14)
"""
PY_280MB = """x=bytearray(280*1024*1024)
x[0]=1
print(14)
"""
CPP_300MB = ('#include <cstdlib>\n#include <cstring>\n'
             'int main(){long n=300L*1024*1024;char*p=(char*)malloc(n);memset(p,1,n);return p[0]==1?0:0;}')

CASES = [
    ("C++ AC", 1002, "C++", 'extern "C" int printf(const char*,...); int main(){printf("14\\n");return 0;}'),
    ("C++ WA", 1002, "C++", 'extern "C" int printf(const char*,...); int main(){printf("15\\n");return 0;}'),
    ("C++ CE", 1002, "C++", 'int main( { broken }'),
    ("C++ RE", 1002, "C++", 'int main(){int*p=0;*p=1;return 0;}'),
    ("C++ TLE", 1002, "C++", 'int main(){while(1){volatile int x=1;}return 0;}'),
    ("C AC", 1002, "C", '#include <stdio.h>\nint main(){printf("14\\n");return 0;}'),
    ("Java AC", 1002, "Java", 'public class Main{public static void main(String[] a){System.out.println("14");}}'),
    ("Py3 AC", 1002, "Python3", 'print(14)'),
    ("Go AC", 1002, "Golang", 'package main\nimport "fmt"\nfunc main(){fmt.Println(14)}'),
    ("5点全WA", 1000, "C++", 'int main(){return 0;}'),
    ("C++ TLE五点", 1000, "C++", 'int main(){while(1){volatile int x=1;}return 0;}'),
    ("Py3 TLE", 1002, "Python3", 'while True:\n    pass\n'),
    ("Py3 忙等1.5s", 1002, "Python3", PY_1_5S),
    ("Py3 280MB", 1002, "Python3", PY_280MB),
    ("C++ 300MB", 1002, "C++", CPP_300MB),
]


def main():
    uid, uname = mysql("hoj", "SELECT uuid,username FROM user_info WHERE username='admin' LIMIT 1;").split("\t")
    jt = java_token()
    base = int(mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
    print("Java token 长度 {}；测试用户 {}；基线 MAX(submit_id)={}".format(len(jt), uname, base))

    created = []

    def insert(pid, lang, code):
        esc = code.replace("'", "''")
        mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                     "VALUES ({},'x','{}','{}',NOW(),5,'{}','{}',{},0,0,0,0);".format(pid, uid, uname, esc, lang, len(code)))
        sid = int(mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
        created.append(sid)
        return sid

    mismatch = 0
    print("\n{:<14} {:<26} {:<26} 结果".format("用例", "Java 状态/耗时/内存/分数", "Go 状态/耗时/内存/分数"))
    print("-" * 96)
    try:
        for label, pid, lang, code in CASES:
            sj = insert(pid, lang, code)
            sg = insert(pid, lang, code)
            rj = post(JAVA_URL_PORT, jt, sj, pid, lang, code, uid, uname)
            rg = post(GO_URL_PORT, GO_TOKEN, sg, pid, lang, code, uid, uname)
            jj, jc = fetch(sj)
            gj, gc = fetch(sg)

            diffs = diff_judge(jj, gj)
            if len(jc) != len(gc):
                diffs.append("case 数 {}≠{}".format(len(jc), len(gc)))
            else:
                for a, b in zip(jc, gc):
                    diffs.extend(diff_case(a, b))

            js = "{}/{}/{}/{}".format(jj[0], jj[1], jj[2], jj[3])
            gs = "{}/{}/{}/{}".format(gj[0], gj[1], gj[2], gj[3])
            ok = not diffs
            if not ok:
                mismatch += 1
            print("{:<14} {:<26} {:<26} {}".format(label, js, gs, "一致" if ok else "!! " + "; ".join(diffs)))
            if not ok:
                print("   java judge={} cases={}".format(jj, jc))
                print("   go   judge={} cases={}".format(gj, gc))
            if rj != "200" or rg != "200":
                print("   响应 java={!r} go={!r}".format(rj, rg))
    finally:
        for sid in created:
            mysql("hoj", "DELETE FROM judge_case WHERE submit_id={}; DELETE FROM judge WHERE submit_id={};".format(sid, sid))
        after = int(mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
        print("-" * 96)
        print("共 {} 组，不一致 {} 组".format(len(CASES), mismatch))
        print("清理完成，MAX(submit_id)={}（基线 {}）".format(after, base))
    return 0 if mismatch == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
