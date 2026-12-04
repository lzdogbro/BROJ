#!/usr/bin/env python3
"""SPJ 题 Java / Go 逐字段对拍（GESP001 / GESP011 / IE001）。

用法（在 ubt 上跑）：
    python3 scripts/difftest_spj.py

前提：Java 8088、Go 18088 都可用；三道题的 /judge/spj/<pid>/ 已有匹配 case_version 的产物。
测试行会清理。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import difftest as base  # noqa: E402


def cpp_print(s):
    return 'extern "C" int printf(const char*,...); int main(){printf("%s\\n");return 0;}' % s


ANS_2467 = "DCCCDADCCACDDADFTFFTFFFFT"
ANS_2470 = "DCCACBDCCACDABDFFFFTFFFTF"
ANS_2475 = "AACBDABDDABDCBDADDCCDCDCDFTTFTTTTTT"

CASES = [
    ("GESP001 全对", 2467, cpp_print(ANS_2467)),
    ("GESP001 部分40", 2467, cpp_print(ANS_2467[:10])),
    ("GESP001 全错", 2467, cpp_print("X" * len(ANS_2467))),
    ("GESP011 全对", 2470, cpp_print(ANS_2470)),
    ("GESP011 部分40", 2470, cpp_print(ANS_2470[:10])),
    ("GESP011 全错", 2470, cpp_print("X" * len(ANS_2470))),
    ("IE001 70分", 2475, cpp_print(ANS_2475)),
    ("IE001 56分", 2475, cpp_print(ANS_2475[:28])),
    ("IE001 全错", 2475, cpp_print("X" * len(ANS_2475))),
]


def main():
    uid, uname = base.mysql("hoj", "SELECT uuid,username FROM user_info WHERE username='admin' LIMIT 1;").split("\t")
    jt = base.java_token()
    baseline = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
    print("Java token 长度 {}；基线 MAX(submit_id)={}".format(len(jt), baseline))

    created = []

    def insert(pid, lang, code):
        esc = code.replace("'", "''")
        base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                          "VALUES ({},'x','{}','{}',NOW(),5,'{}','{}',{},0,0,0,0);".format(pid, uid, uname, esc, lang, len(code)))
        sid = int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(uid)).strip())
        created.append(sid)
        return sid

    mismatch = 0
    print("\n{:<16} {:<24} {:<24} 结果".format("用例", "Java 状态/耗时/分数", "Go 状态/耗时/分数"))
    print("-" * 92)
    try:
        for label, pid, code in CASES:
            sj = insert(pid, "C++", code)
            sg = insert(pid, "C++", code)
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
    finally:
        for sid in created:
            base.mysql("hoj", "DELETE FROM judge_case WHERE submit_id={}; DELETE FROM judge WHERE submit_id={};".format(sid, sid))
        after = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
        print("-" * 92)
        print("共 {} 组，不一致 {} 组".format(len(CASES), mismatch))
        print("清理完成，MAX(submit_id)={}（基线 {}）".format(after, baseline))
    return 0 if mismatch == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
