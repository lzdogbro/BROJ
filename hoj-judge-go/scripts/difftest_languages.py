#!/usr/bin/env python3
"""20 种语言的 Java / Go 矩阵对拍：AC、CE、非 C/C++ 时限倍率、内存倍率。

临时创建一道题（1 测试点，限 1000ms/256MB，输入 "1 2"，期望 "3\\n"），
逐语言跑完清理。

用法（在 ubt 上跑）：
    python3 scripts/difftest_languages.py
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
C_STYLE = {"C", "C With O2", "C++", "C++ With O2", "C++ 17", "C++ 17 With O2", "C++ 20", "C++ 20 With O2"}

C_AC = '#include <stdio.h>\nint main(){printf("3\\n");return 0;}\n'
CPP_AC = '#include <iostream>\nint main(){std::cout<<"3\\n";return 0;}\n'
JAVA_AC = 'public class Main{public static void main(String[] a){System.out.println(3);}}\n'
PY_AC = 'print(3)\n'
GO_AC = 'package main\nimport "fmt"\nfunc main(){fmt.Println(3)}\n'
CS_AC = 'using System; class Program{static void Main(){Console.WriteLine(3);}}\n'
PHP_AC = '<?php echo "3\\n";'
JS_AC = 'console.log(3);\n'
RB_AC = 'puts 3\n'
RS_AC = 'fn main(){println!("3");}\n'

C_CE = 'int main( { broken }\n'
JAVA_CE = 'public class Main { int x = ; }\n'
PY_CE = 'def f(:\n'
GO_CE = 'package main\nfunc main( {\n'
CS_CE = 'class Program { static void Main( { } }\n'
RS_CE = 'fn main( {\n'

C_BUSY = '''#include <time.h>
#include <stdio.h>
int main(){clock_t s=clock();volatile long x=0;
while((double)(clock()-s)/CLOCKS_PER_SEC<1.5){x++;}printf("3\\n");return 0;}
'''
JAVA_BUSY = '''public class Main{public static void main(String[] a){
long s=System.nanoTime();long x=0;while(System.nanoTime()-s<1500000000L){x++;}System.out.println(3);}}
'''
PY_BUSY = '''import time
t=time.time()
while time.time()-t<1.5:
    pass
print(3)
'''
GO_BUSY = '''package main
import ("fmt";"time")
func main(){s:=time.Now();for time.Since(s)<1500*time.Millisecond{};fmt.Println(3)}
'''
CS_BUSY = '''using System; class Program{static void Main(){
var s=DateTime.UtcNow;while((DateTime.UtcNow-s).TotalSeconds<1.5){}Console.WriteLine(3);}}
'''
PHP_BUSY = '<?php $s=microtime(true); while(microtime(true)-$s<1.5){} echo "3\\n";'
JS_BUSY = 'const s=Date.now(); while(Date.now()-s<1500){} console.log(3);\n'
RB_BUSY = 's=Time.now; while Time.now-s<1.5; end; puts 3\n'
RS_BUSY = 'use std::time::Instant; fn main(){let s=Instant::now(); while s.elapsed().as_secs_f64()<1.5 {} println!("3");}\n'

PY_MEM = 'x=bytearray(280*1024*1024)\nx[0]=1\nprint(3)\n'
JAVA_MEM = 'public class Main{public static void main(String[] a){byte[] b=new byte[280*1024*1024];java.util.Arrays.fill(b,(byte)1);System.out.println(3);}}\n'
GO_MEM = 'package main\nimport "fmt"\nfunc main(){b:=make([]byte,280<<20);for i:=range b{b[i]=1};fmt.Println(3)}\n'
JS_MEM = 'const b=Buffer.alloc(280*1024*1024,1); console.log(3);\n'
CS_MEM = 'using System; class Program{static void Main(){byte[] b=new byte[280*1024*1024];for(int i=0;i<b.Length;i++)b[i]=1;Console.WriteLine(3);}}\n'
CPP_MEM = '#include <iostream>\n#include <cstring>\n#include <cstdlib>\nint main(){char*p=(char*)malloc(280L*1024*1024);memset(p,1,280L*1024*1024);std::cout<<"3\\n";return 0;}\n'

LANG_AC = {
    "C": C_AC, "C With O2": C_AC,
    "C++": CPP_AC, "C++ With O2": CPP_AC, "C++ 17": CPP_AC, "C++ 17 With O2": CPP_AC,
    "C++ 20": CPP_AC, "C++ 20 With O2": CPP_AC,
    "Java": JAVA_AC, "Python2": PY_AC, "Python3": PY_AC, "PyPy2": PY_AC, "PyPy3": PY_AC,
    "Golang": GO_AC, "C#": CS_AC, "PHP": PHP_AC, "JavaScript Node": JS_AC,
    "JavaScript V8": JS_AC, "Ruby": RB_AC, "Rust": RS_AC,
}
LANG_CE = {
    "C": C_CE, "C With O2": C_CE,
    "C++": C_CE, "C++ With O2": C_CE, "C++ 17": C_CE, "C++ 17 With O2": C_CE,
    "C++ 20": C_CE, "C++ 20 With O2": C_CE,
    "Java": JAVA_CE, "Python2": PY_CE, "Python3": PY_CE, "PyPy2": PY_CE, "PyPy3": PY_CE,
    "Golang": GO_CE, "C#": CS_CE, "Rust": RS_CE,
}
LANG_BUSY = {
    "C": C_BUSY, "C With O2": C_BUSY,
    "C++": C_BUSY, "C++ With O2": C_BUSY, "C++ 17": C_BUSY, "C++ 17 With O2": C_BUSY,
    "C++ 20": C_BUSY, "C++ 20 With O2": C_BUSY,
    "Java": JAVA_BUSY, "Python2": PY_BUSY, "Python3": PY_BUSY, "PyPy2": PY_BUSY, "PyPy3": PY_BUSY,
    "Golang": GO_BUSY, "C#": CS_BUSY, "PHP": PHP_BUSY, "JavaScript Node": JS_BUSY,
    "JavaScript V8": JS_BUSY, "Ruby": RB_BUSY, "Rust": RS_BUSY,
}
LANG_MEM = {
    "Python3": PY_MEM, "Java": JAVA_MEM, "Golang": GO_MEM, "JavaScript Node": JS_MEM,
    "C#": CS_MEM, "C++": CPP_MEM,
}


def cmp_judge(a, b, mem_tol):
    d = []
    if a[0] != b[0]:
        d.append("status {}≠{}".format(a[0], b[0]))
    if a[3] != b[3]:
        d.append("score {}≠{}".format(a[3], b[3]))
    if base.unhex(a[4]) != base.unhex(b[4]):
        d.append("error_message")
    if not base.cmp_int(a[1], b[1], 250):
        d.append("time {}≠{}".format(a[1], b[1]))
    if not base.cmp_int(a[2], b[2], mem_tol):
        d.append("memory {}≠{}".format(a[2], b[2]))
    return d


def cmp_case(a, b, mem_tol):
    d = []
    if a[0] != b[0]:
        d.append("seq")
    if a[1] != b[1]:
        d.append("status {}≠{}".format(a[1], b[1]))
    if a[4] != b[4]:
        d.append("score {}≠{}".format(a[4], b[4]))
    if base.unhex(a[5]) != base.unhex(b[5]):
        d.append("user_output")
    if a[6] != b[6]:
        d.append("input_data")
    if a[7] != b[7]:
        d.append("case_id")
    if a[8] != b[8]:
        d.append("group_num")
    if a[9] != b[9]:
        d.append("mode")
    if not base.cmp_int(a[2], b[2], 250):
        d.append("time {}≠{}".format(a[2], b[2]))
    if not base.cmp_int(a[3], b[3], mem_tol):
        d.append("memory {}≠{}".format(a[3], b[3]))
    return d


def sh(cmd, inp=None):
    r = subprocess.run(cmd, shell=True, input=inp, capture_output=True, text=True)
    return r.returncode, r.stdout.strip(), r.stderr.strip()


def doctl(cmd):
    return sh("docker exec hoj-judgeserver sh -c " + shlex.quote(cmd))


def put(path, content):
    rc, _, err = sh("docker exec -i hoj-judgeserver sh -c " + shlex.quote("cat > " + path), inp=content)
    if rc != 0:
        raise RuntimeError("写入 %s 失败: %s" % (path, err))


def make_cases():
    cases = []
    for lang, code in LANG_AC.items():
        cases.append((lang, "AC", code, 0))
    for lang, code in LANG_CE.items():
        cases.append((lang, "CE", code, -2))
    for lang, code in LANG_BUSY.items():
        cases.append((lang, "倍率", code, 1 if lang in C_STYLE else 0))
    for lang, code in LANG_MEM.items():
        cases.append((lang, "内存倍率", code, 2 if lang in C_STYLE else 0))
    return cases


def main():
    uid, uname = base.mysql("hoj", "SELECT uuid,username FROM user_info WHERE username='admin' LIMIT 1;").split("\t")
    jt = base.java_token()
    baseline = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
    pid = int(base.mysql("hoj", "SELECT IFNULL(MAX(id),0)+1 FROM problem;").strip())
    version = "lang-%d" % int(time.time())
    cases = make_cases()
    only = os.environ.get("ONLY")
    if only:
        cases = [c for c in cases if only in (c[0] + " " + c[1])]
    print("临时题目 id={} 基线 MAX(submit_id)={} 用例 {} 组".format(pid, baseline, len(cases)))

    base.mysql("hoj", "INSERT INTO problem (id,problem_id,title,author,type,time_limit,memory_limit,stack_limit,"
                      "difficulty,io_score,judge_mode,judge_case_mode,is_remove_end_blank,auth,is_upload_case,"
                      "case_version) VALUES ({},'LANG001','语言矩阵临时测试','admin',0,1000,256,128,0,100,"
                      "'default','default',1,1,1,'{}');".format(pid, version))
    tdir = "/judge/test_case/problem_%d" % pid
    created = []
    try:
        doctl("mkdir -p %s" % tdir)
        info = {"mode": "default", "version": version, "judgeCaseMode": "default", "testCasesSize": 1,
                "testCases": [{
                    "caseId": 999200, "score": 100, "inputName": "1.in", "outputName": "1.out",
                    "outputMd5": hashlib.md5(ANSWER.encode()).hexdigest(),
                    "outputSize": len(ANSWER.encode()),
                    "allStrippedOutputMd5": hashlib.md5(b"3").hexdigest(),
                    "EOFStrippedOutputMd5": hashlib.md5(b"3").hexdigest(),
                }]}
        put(tdir + "/1.in", "1 2\n")
        put(tdir + "/1.out", ANSWER)
        put(tdir + "/info", json.dumps(info, separators=(",", ":")))

        mismatch = 0
        oracle = 0
        print("\n{:<20} {:<8} {:<20} {:<20} 结果".format("语言", "用例", "Java 状态/耗时/内存", "Go 状态/耗时/内存"))
        print("-" * 104)
        for lang, label, code, expect in cases:
            sids = []
            for port, token in ((base.JAVA_URL_PORT, jt), (base.GO_URL_PORT, base.GO_TOKEN)):
                esc = code.replace("'", "''")
                base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                                  "VALUES ({},'LANG001','{}','{}',NOW(),5,'{}','{}',{},0,0,0,0);".format(
                                      pid, uid, uname, esc, lang, len(code)))
                sid = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
                created.append(sid)
                sids.append(sid)
                base.post(port, token, sid, pid, lang, code, uid, uname)

            jj, jc = base.fetch(sids[0])
            gj, gc = base.fetch(sids[1])
            # 解释型语言的首次运行会把解释器 page cache 记进 cgroup，内存读数可比性差；
            # AC 用例放宽到 64MB，MLE 用例仍用 8MB（判题内存已被钳到上限）。
            mem_tol = 65536 if expect == 0 else 8192
            diffs = cmp_judge(jj, gj, mem_tol)
            if len(jc) != len(gc):
                diffs.append("case 数 {}≠{}".format(len(jc), len(gc)))
            else:
                for a, b in zip(jc, gc):
                    diffs.extend(cmp_case(a, b, mem_tol))
            if int(jj[0]) != expect:
                oracle += 1
                diffs.append("Java 期望 {} 实际 {}".format(expect, jj[0]))
            if diffs:
                mismatch += 1
            js = "{}/{}/{}".format(jj[0], jj[1], jj[2])
            gs = "{}/{}/{}".format(gj[0], gj[1], gj[2])
            print("{:<20} {:<8} {:<20} {:<20} {}".format(
                lang, label, js, gs, "一致" if not diffs else "!! " + "; ".join(diffs)))
            if diffs:
                print("   java judge={} cases={}".format(jj, jc))
                print("   go   judge={} cases={}".format(gj, gc))
        print("-" * 104)
        print("共 {} 组，不一致 {} 组，Java 与预期不符 {} 组".format(len(cases), mismatch, oracle))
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
