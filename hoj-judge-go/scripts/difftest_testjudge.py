#!/usr/bin/env python3
"""在线自测 /test-judge 的 Java / Go 逐字段对拍（直连判题机，不写库）。

用法（在 ubt 上跑）：
    python3 scripts/difftest_testjudge.py
"""
import json
import os
import shlex
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import difftest as base  # noqa: E402

CPP_SUM = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<a+b<<std::endl;return 0;}
'''
CPP_WA = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<0<<std::endl;return 0;}
'''
CPP_CE = 'int main( { broken }'
CPP_RE = 'int main(){int*p=0;*p=1;return 0;}'
CPP_TLE = 'int main(){while(1){volatile int x=1;}return 0;}'
CPP_TRAIL = '''#include <iostream>
int main(){std::cout<<"3   "<<std::endl;return 0;}
'''
CPP_EXTRA = '''#include <iostream>
#include "extra.h"
int main(){std::cout<<X<<std::endl;return 0;}
'''
CPP_FILEIO = '''#include <fstream>
int main(){std::ifstream in("input.txt");int a,b;in>>a>>b;std::ofstream out("output.txt");out<<a+b<<std::endl;return 0;}
'''
PY_AC = 'print(3)'
PY_BUSY = '''import time
t=time.monotonic()
while time.monotonic()-t < 1.5:
    pass
print(3)
'''

BASE_LIMITS = {"timeLimit": 1000, "memoryLimit": 256, "stackLimit": 128}


def req(code, language="C++", test_input="1 2", expected="3\n", **kw):
    body = {
        "uniqueKey": "difftest-" + str(abs(hash(code)) % 100000),
        "code": code, "language": language,
        "testCaseInput": test_input, "expectedOutput": expected,
        "isRemoveEndBlank": True, "problemJudgeMode": "default",
        "isFileIO": False, "ioReadFileName": "", "ioWriteFileName": "",
        "extraFile": None,
    }
    body.update(BASE_LIMITS)
    body.update(kw)
    return body


CASES = [
    ("C++ AC", req(CPP_SUM)),
    ("C++ WA", req(CPP_WA)),
    ("C++ CE", req(CPP_CE)),
    ("C++ RE", req(CPP_RE)),
    ("C++ TLE", req(CPP_TLE)),
    ("Py3 AC", req(PY_AC, "Python3")),
    ("Py3 忙等1.5s(倍率)", req(PY_BUSY, "Python3")),
    ("行尾空白+去空白", req(CPP_TRAIL, expected="3")),
    ("行尾空白+不去", req(CPP_TRAIL, expected="3", isRemoveEndBlank=False)),
    ("无期望输出", req(CPP_SUM, expected=None)),
    ("额外头文件", req(CPP_EXTRA, expected="3\n", extraFile={"extra.h": "#define X 3\n"})),
    ("文件IO", req(CPP_FILEIO, expected="3\n", isFileIO=True,
                 ioReadFileName="input.txt", ioWriteFileName="output.txt")),
]


def sh(cmd):
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True)
    return r.stdout.strip(), r.stderr.strip()


def post(port, token, body):
    payload = json.dumps(body)
    script = (
        "import json,urllib.request;"
        "p=json.loads(" + repr(payload) + ");p['token']=" + repr(token) + ";"
        "d=json.dumps(p).encode();"
        f"r=urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:{port}/test-judge',d,"
        "{'Content-Type':'application/json'}),timeout=180);"
        "print(r.read().decode())"
    )
    out, err = sh("docker exec -e PYTHONIOENCODING=utf-8 hoj-judgeserver python3 -c " + shlex.quote(script))
    if not out:
        raise RuntimeError(err[-300:])
    return json.loads(out)


def diff(a, b):
    d = []
    if a.get("status") != b.get("status"):
        d.append("status {}≠{}".format(a.get("status"), b.get("status")))
    if abs(int(a.get("time") or 0) - int(b.get("time") or 0)) > 250:
        d.append("time {}≠{}".format(a.get("time"), b.get("time")))
    if abs(int(a.get("memory") or 0) - int(b.get("memory") or 0)) > 8192:
        d.append("memory {}≠{}".format(a.get("memory"), b.get("memory")))
    if (a.get("stdout") or "") != (b.get("stdout") or ""):
        d.append("stdout")
    if (a.get("stderr") or "") != (b.get("stderr") or ""):
        d.append("stderr")
        print("   java stderr={!r}\n   go   stderr={!r}".format(a.get("stderr"), b.get("stderr")))
    return d


def main():
    jt = base.java_token()
    print("Java token 长度 {}".format(len(jt)))
    mismatch = 0
    print("\n{:<22} {:<22} {:<22} 结果".format("用例", "Java 状态/耗时/内存", "Go 状态/耗时/内存"))
    print("-" * 90)
    for label, body in CASES:
        rj = post(base.JAVA_URL_PORT, jt, body)
        rg = post(base.GO_URL_PORT, base.GO_TOKEN, body)
        dj, dg = rj.get("data") or {}, rg.get("data") or {}
        ds = "{}".format("status=%s time=%s mem=%s" % (dj.get("status"), dj.get("time"), dj.get("memory")))
        gs = "{}".format("status=%s time=%s mem=%s" % (dg.get("status"), dg.get("time"), dg.get("memory")))
        diffs = diff(dj, dg)
        if diffs:
            mismatch += 1
        print("{:<22} {:<22} {:<22} {}".format(label, ds, gs, "一致" if not diffs else "!! " + "; ".join(diffs)))
        if diffs:
            print("   java={}\n   go  ={}".format(dj, dg))
    print("-" * 90)
    print("共 {} 组，不一致 {} 组".format(len(CASES), mismatch))
    return 0 if mismatch == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
