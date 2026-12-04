#!/usr/bin/env python3
"""文件 IO 题 Java / Go 逐字段对拍。

会临时创建一道 is_file_io=1 的题（problem id = max+1）与测试数据，
跑完 7 种情况后完整清理。

用法（在 ubt 上跑）：
    python3 scripts/difftest_fileio.py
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

ANSWER = "3\n"

USER_AC = '''#include <fstream>
int main(){std::ifstream in("input.txt");int a,b;in>>a>>b;std::ofstream out("output.txt");out<<a+b<<std::endl;return 0;}
'''
USER_WA = '''#include <fstream>
int main(){std::ifstream in("input.txt");int a,b;in>>a>>b;std::ofstream out("output.txt");out<<0<<std::endl;return 0;}
'''
USER_NOOUT = '''#include <fstream>
int main(){std::ifstream in("input.txt");int a,b;in>>a>>b;return 0;}
'''
USER_STDOUT = '''#include <iostream>
int main(){int a,b;std::cin>>a>>b;std::cout<<a+b<<std::endl;return 0;}
'''
USER_RE = '''#include <cstdio>
int main(){fprintf(stderr,"boom before crash\\n");int*p=0;*p=1;return 0;}
'''
USER_TLE = 'int main(){while(1){volatile int x=1;}return 0;}'
USER_TRAIL = '''#include <fstream>
int main(){std::ifstream in("input.txt");int a,b;in>>a>>b;std::ofstream out("output.txt");out<<"3 "<<std::endl;return 0;}
'''

CASES = [
    ("AC", USER_AC),
    ("WA", USER_WA),
    ("无输出", USER_NOOUT),
    ("写 stdout", USER_STDOUT),
    ("RE", USER_RE),
    ("TLE", USER_TLE),
    ("行尾空格", USER_TRAIL),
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
    version = "fio-%d" % int(time.time())
    print("临时题目 id={} version={} 基线 MAX(submit_id)={}".format(pid, version, baseline))

    base.mysql("hoj", "INSERT INTO problem (id,problem_id,title,author,type,time_limit,memory_limit,stack_limit,"
                      "difficulty,io_score,judge_mode,judge_case_mode,is_remove_end_blank,auth,is_upload_case,"
                      "is_file_io,io_read_file_name,io_write_file_name,case_version) VALUES "
                      "({},'FIO001','文件IO临时测试','admin',1,1000,256,128,0,100,'default','default',1,1,1,"
                      "1,'input.txt','output.txt','{}');".format(pid, version))

    tdir = "/judge/test_case/problem_%d" % pid
    created = []
    try:
        doctl("mkdir -p %s" % tdir)
        info = {
            "mode": "default", "version": version, "judgeCaseMode": "default", "testCasesSize": 1,
            "testCases": [{
                "caseId": 999002, "score": 100, "inputName": "1.in", "outputName": "1.out",
                "outputMd5": hashlib.md5(ANSWER.encode()).hexdigest(),
                "outputSize": len(ANSWER.encode()),
                "allStrippedOutputMd5": hashlib.md5(b"3").hexdigest(),
                "EOFStrippedOutputMd5": hashlib.md5(b"3").hexdigest(),
            }],
        }
        put(tdir + "/1.in", "1 2\n")
        put(tdir + "/1.out", ANSWER)
        put(tdir + "/info", json.dumps(info, separators=(",", ":")))

        mismatch = 0
        print("\n{:<12} {:<24} {:<24} 结果".format("用例", "Java 状态/耗时/分数", "Go 状态/耗时/分数"))
        print("-" * 88)
        for label, code in CASES:
            esc = code.replace("'", "''")
            base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                              "VALUES ({},'FIO001','{}','{}',NOW(),5,'{}','C++',{},0,0,0,0);".format(pid, uid, uname, esc, len(code)))
            sj = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
            created.append(sj)

            esc = code.replace("'", "''")
            base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                              "VALUES ({},'FIO001','{}','{}',NOW(),5,'{}','C++',{},0,0,0,0);".format(pid, uid, uname, esc, len(code)))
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
            print("{:<12} {:<24} {:<24} {}".format(label, js, gs, "一致" if ok else "!! " + "; ".join(diffs)))
            if not ok:
                print("   java judge={} cases={}".format(jj, jc))
                print("   go   judge={} cases={}".format(gj, gc))
            if rj != "200" or rg != "200":
                print("   响应 java={!r} go={!r}".format(rj, rg))
        print("-" * 88)
        print("共 {} 组，不一致 {} 组".format(len(CASES), mismatch))
        return 0 if mismatch == 0 else 1
    finally:
        for sid in created:
            base.mysql("hoj", "DELETE FROM judge_case WHERE submit_id={}; DELETE FROM judge WHERE submit_id={};".format(sid, sid))
        base.mysql("hoj", "DELETE FROM problem WHERE id={};".format(pid))
        doctl("rm -rf %s" % tdir)
        after = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
        print("清理完成：problem 残留={}，MAX(submit_id)={}（基线 {}）".format(
            base.mysql("hoj", "SELECT COUNT(*) FROM problem WHERE id={};".format(pid)).strip(), after, baseline))


if __name__ == "__main__":
    sys.exit(main())
