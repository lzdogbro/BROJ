#!/usr/bin/env python3
"""子任务计分 Java / Go 逐字段对拍。

对 subtask_lowest / subtask_average / ergodic_without_error 三种模式各临时造一道题
（6 个测试点、3 个组，组内分值不同），跑 AC / 单点失败 / 全错 后完整清理。

用法（在 ubt 上跑）：
    python3 scripts/difftest_subtask.py
"""
import hashlib
import json
import os
import shlex
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import difftest as base  # noqa: E402

# 6 个点、3 组，组内分值不同，便于区分 lowest / average
TESTS = [
    # seq, group, score, input, output
    (1, 1, 10, "1 1\n", "2\n"),
    (2, 1, 20, "2 2\n", "4\n"),
    (3, 2, 30, "3 3\n", "6\n"),
    (4, 2, 40, "4 4\n", "8\n"),
    (5, 3, 50, "5 5\n", "10\n"),
    (6, 3, 60, "6 6\n", "12\n"),
]
TOTAL_SCORE = sum(t[2] for t in TESTS)

USER_AC = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<a+b<<std::endl;return 0;}
'''
# 只在第 3 个点（group2 第一个）失败
USER_FAIL3 = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;if(a==3){std::cout<<0<<std::endl;}else{std::cout<<a+b<<std::endl;}return 0;}
'''
USER_ALLWRONG = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<0<<std::endl;return 0;}
'''

CASES = [("AC", USER_AC), ("第3点失败", USER_FAIL3), ("全错", USER_ALLWRONG)]
MODES = ["subtask_lowest", "subtask_average", "ergodic_without_error"]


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
    print("基线 MAX(submit_id)={} 总分={}".format(baseline, TOTAL_SCORE))

    mismatch = 0
    for mode in MODES:
        pid = int(base.mysql("hoj", "SELECT IFNULL(MAX(id),0)+1 FROM problem;").strip())
        version = "sub-%s-%d" % (mode, int(time.time()))
        base.mysql("hoj", "INSERT INTO problem (id,problem_id,title,author,type,time_limit,memory_limit,stack_limit,"
                          "difficulty,io_score,judge_mode,judge_case_mode,is_remove_end_blank,auth,is_upload_case,"
                          "case_version) VALUES ({},'SUB001','子任务临时测试','admin',1,1000,256,128,0,{},"
                          "'default','{}',1,1,1,'{}');".format(pid, TOTAL_SCORE, mode, version))
        tdir = "/judge/test_case/problem_%d" % pid
        created = []
        try:
            doctl("mkdir -p %s" % tdir)
            cases = []
            for seq, group, score, inp, out in TESTS:
                name = "%d" % seq
                put(tdir + "/%s.in" % name, inp)
                put(tdir + "/%s.out" % name, out)
                cases.append({
                    "caseId": 999100 + seq, "groupNum": group, "score": score,
                    "inputName": name + ".in", "outputName": name + ".out",
                    "outputMd5": hashlib.md5(out.encode()).hexdigest(),
                    "outputSize": len(out.encode()),
                    "allStrippedOutputMd5": hashlib.md5(out.strip().encode()).hexdigest(),
                    "EOFStrippedOutputMd5": hashlib.md5(out.strip().encode()).hexdigest(),
                })
            info = {"mode": "default", "version": version, "judgeCaseMode": mode,
                    "testCasesSize": len(cases), "testCases": cases}
            put(tdir + "/info", json.dumps(info, separators=(",", ":")))

            print("\n== {} (pid={}) ==".format(mode, pid))
            for label, code in CASES:
                sids = []
                for port, token in ((base.JAVA_URL_PORT, jt), (base.GO_URL_PORT, base.GO_TOKEN)):
                    esc = code.replace("'", "''")
                    base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                                      "VALUES ({},'SUB001','{}','{}',NOW(),5,'{}','C++',{},0,0,0,0);".format(pid, uid, uname, esc, len(code)))
                    sid = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
                    created.append(sid)
                    sids.append(sid)
                    base.post(port, token, sid, pid, "C++", code, uid, uname)
                jj, jc = base.fetch(sids[0])
                gj, gc = base.fetch(sids[1])
                diffs = base.diff_judge(jj, gj)
                if len(jc) != len(gc):
                    diffs.append("case 数 {}≠{}".format(len(jc), len(gc)))
                else:
                    for a, b in zip(jc, gc):
                        diffs.extend(base.diff_case(a, b))
                if diffs:
                    mismatch += 1
                print("{:<10} java={} go={} {}".format(
                    label, jj, gj, "一致" if not diffs else "!! " + "; ".join(diffs)))
                if diffs:
                    print("   java cases={}\n   go   cases={}".format(jc, gc))
        finally:
            for sid in created:
                base.mysql("hoj", "DELETE FROM judge_case WHERE submit_id={}; DELETE FROM judge WHERE submit_id={};".format(sid, sid))
            base.mysql("hoj", "DELETE FROM problem WHERE id={};".format(pid))
            doctl("rm -rf %s" % tdir)
    after = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
    print("\n共 {} 组，不一致 {}；清理后 MAX(submit_id)={}（基线 {}）".format(len(MODES) * len(CASES), mismatch, after, baseline))
    return 0 if mismatch == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
