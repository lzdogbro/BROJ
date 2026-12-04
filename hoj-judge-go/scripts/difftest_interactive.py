#!/usr/bin/env python3
"""交互题 Java / Go 逐字段对拍。

会临时创建一道交互题（problem id = max+1）、测试数据与交互程序产物，
跑完 AC / WA / RE / TLE / 无输出 / Broken Pipe 六种情况后完整清理。

用法（在 ubt 上跑）：
    python3 scripts/difftest_interactive.py
"""
import json
import os
import shlex
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import difftest as base  # noqa: E402

INTERACTOR = r'''#include "testlib.h"
#include <bits/stdc++.h>
using namespace std;
int main(int argc, char* argv[]) {
    registerInteraction(argc, argv);
    int a = inf.readInt();
    int b = inf.readInt();
    cout << a << " " << b << endl;
    int ans = ouf.readInt();
    if (ans == a + b) {
        quitf(_ok, "correct: %d", ans);
    } else {
        quitf(_wa, "expected %d, found %d", a + b, ans);
    }
}
'''

USER_AC = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<a+b<<std::endl;return 0;}
'''
USER_WA = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<0<<std::endl;return 0;}
'''
USER_RE = 'int main(){int*p=0;*p=1;return 0;}'
USER_TLE = 'int main(){while(1){volatile int x=1;}return 0;}'
USER_NOOUT = 'int main(){return 0;}'
USER_BP_AC = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<a+b<<std::endl;for(;;){std::cout<<"x"<<std::endl;}return 0;}
'''
USER_BP_WA = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<0<<std::endl;for(;;){std::cout<<"x"<<std::endl;}return 0;}
'''

CASES = [
    ("AC", USER_AC),
    ("WA", USER_WA),
    ("RE", USER_RE),
    ("TLE", USER_TLE),
    ("无输出", USER_NOOUT),
    ("BrokenPipe+AC", USER_BP_AC),
    ("BrokenPipe+WA", USER_BP_WA),
]


def sh(cmd, inp=None):
    r = subprocess.run(cmd, shell=True, input=inp, capture_output=True, text=True)
    return r.returncode, r.stdout.strip(), r.stderr.strip()


def doctl(cmd):
    return sh("docker exec hoj-judgeserver sh -c " + shlex.quote(cmd))


def put(path, content):
    rc, _, err = sh("docker exec -i hoj-judgeserver sh -c " + shlex.quote("cat > " + path), inp=content)
    if rc != 0:
        raise RuntimeError("写入 %s 失败: %s" % (path, err))


def main():
    uid, uname = base.mysql("hoj", "SELECT uuid,username FROM user_info WHERE username='admin' LIMIT 1;").split("\t")
    jt = base.java_token()
    baseline = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
    pid = int(base.mysql("hoj", "SELECT IFNULL(MAX(id),0)+1 FROM problem;").strip())
    version = "itest-%d" % int(time.time())
    print("临时题目 id={} version={} 基线 MAX(submit_id)={}".format(pid, version, baseline))

    esc = INTERACTOR.replace("'", "''")
    base.mysql("hoj", "INSERT INTO problem (id,problem_id,title,author,type,time_limit,memory_limit,stack_limit,"
                      "difficulty,io_score,judge_mode,judge_case_mode,spj_language,spj_code,case_version,"
                      "is_remove_end_blank,auth,is_upload_case) VALUES "
                      "({},'ITEST001','交互题临时测试','admin',1,1000,256,128,0,100,'interactive','default',"
                      "'C++','{}','{}',1,1,1);".format(pid, esc, version))

    tdir = "/judge/test_case/problem_%d" % pid
    idir = "/judge/interactive/%d" % pid
    created = []
    try:
        doctl("mkdir -p %s %s" % (tdir, idir))
        info = {"mode": "interactive", "version": version, "judgeCaseMode": "default", "testCasesSize": 1,
                "testCases": [{"caseId": 999001, "score": 100, "inputName": "1.in", "outputName": "1.out"}]}
        put(tdir + "/1.in", "1 2\n")
        put(tdir + "/1.out", "3\n")
        put(tdir + "/info", json.dumps(info, separators=(",", ":")))
        put(idir + "/interactive.cpp", INTERACTOR)
        rc, _, err = doctl("cd %s && /usr/bin/g++ -DONLINE_JUDGE -O2 -w -fmax-errors=3 -std=c++14 "
                           "interactive.cpp -lm -o interactive" % idir)
        if rc != 0:
            raise RuntimeError("interactor 编译失败: %s" % err)
        put(idir + "/version", version)
        put(idir + "/stdout", "")
        put(idir + "/stderr", "")

        mismatch = 0
        print("\n{:<16} {:<24} {:<24} 结果".format("用例", "Java 状态/耗时/分数", "Go 状态/耗时/分数"))
        print("-" * 92)
        for label, code in CASES:
            esc = code.replace("'", "''")
            base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                              "VALUES ({},'ITEST001','{}','{}',NOW(),5,'{}','C++',{},0,0,0,0);".format(pid, uid, uname, esc, len(code)))
            sj = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
            created.append(sj)

            esc = code.replace("'", "''")
            base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                              "VALUES ({},'ITEST001','{}','{}',NOW(),5,'{}','C++',{},0,0,0,0);".format(pid, uid, uname, esc, len(code)))
            sg = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
            created.append(sg)

            rj = base.post(base.JAVA_URL_PORT, jt, sj, pid, "C++", code, uid, uname)
            rg = base.post(base.GO_URL_PORT, base.GO_TOKEN, sg, pid, "C++", code, uid, uname)
            jj, jc = base.fetch(sj)
            gj, gc = base.fetch(sg)

            diffs = base.diff_judge(jj, gj)
            if len(jc) != len(gc):
                diffs.append("case 数 {}≠{}".format(len(jc), len(gc)))
            else:
                for a, b in zip(jc, gc):
                    diffs.extend(base.diff_case(a, b))

            js = "{}/{}/{}".format(jj[0], jj[1], jj[3])
            gs = "{}/{}/{}".format(gj[0], gj[1], gj[3])
            ok = not diffs
            if not ok:
                mismatch += 1
            print("{:<16} {:<24} {:<24} {}".format(label, js, gs, "一致" if ok else "!! " + "; ".join(diffs)))
            if not ok:
                print("   java judge={} cases={}".format(jj, jc))
                print("   go   judge={} cases={}".format(gj, gc))
            if rj != "200" or rg != "200":
                print("   响应 java={!r} go={!r}".format(rj, rg))
        # 自动补编译：删掉交互程序与 version，Go 判题应重编并写回 version
        doctl("rm -f %s/interactive %s/version" % (idir, idir))
        esc = USER_AC.replace("'", "''")
        base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                          "VALUES ({},'ITEST001','{}','{}',NOW(),5,'{}','C++',{},0,0,0,0);".format(pid, uid, uname, esc, len(USER_AC)))
        sa = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
        created.append(sa)
        ra = base.post(base.GO_URL_PORT, base.GO_TOKEN, sa, pid, "C++", USER_AC, uid, uname)
        ja, _ = base.fetch(sa)
        _, lsout, _ = doctl("ls %s; echo -n version=; cat %s/version" % (idir, idir))
        ok = ja[0] == "0" and ("version=" + version) in lsout
        if not ok:
            mismatch += 1
        print("自动补编译：{}（响应 {}，judge {}）".format("通过" if ok else "失败", ra, ja))
        print("-" * 92)
        print("共 {} 组 + 自动补编译 1 项，不一致 {} 组".format(len(CASES), mismatch))
        return 0 if mismatch == 0 else 1
    finally:
        for sid in created:
            base.mysql("hoj", "DELETE FROM judge_case WHERE submit_id={}; DELETE FROM judge WHERE submit_id={};".format(sid, sid))
        base.mysql("hoj", "DELETE FROM problem WHERE id={};".format(pid))
        doctl("rm -rf %s %s" % (tdir, idir))
        after = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
        print("清理完成：problem 残留={}，MAX(submit_id)={}（基线 {}）".format(
            base.mysql("hoj", "SELECT COUNT(*) FROM problem WHERE id={};".format(pid)).strip(), after, baseline))


if __name__ == "__main__":
    sys.exit(main())
