#!/usr/bin/env python3
"""B3/B4 验证：OLE 提示文案、COMPILING→JUDGING 过程状态、取消保护。

用法（在 ubt 上跑）：
    python3 scripts/difftest_status.py
"""
import os
import sys
import threading
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import difftest as base  # noqa: E402

OLE_CODE = '''#include <cstdio>
int main(){static char b[1<<20];for(int i=0;i<(1<<20);i++)b[i]='a';for(int j=0;j<100;j++)fwrite(b,1,sizeof(b),stdout);return 0;}
'''
SLOW_CODE = '''public class Main{public static void main(String[] a){while(true){}}}
'''


def insert(pid, lang, code):
    esc = code.replace("'", "''")
    base.mysql("hoj", "INSERT INTO judge (pid,display_pid,uid,username,submit_time,status,code,language,length,version,share,cid,aid) "
                      "VALUES ({},'x','{}','{}',NOW(),5,'{}','{}',{},0,0,0,0);".format(
                          pid, UID, UNAME, esc, lang, len(code)))
    return int(base.mysql("hoj", "SELECT MAX(submit_id) FROM judge WHERE uid='{}';".format(UID)).strip())


def delete(rows):
    for sid in rows:
        base.mysql("hoj", "DELETE FROM judge_case WHERE submit_id={}; DELETE FROM judge WHERE submit_id={};".format(sid, sid))


def post_async(port, token, sid, pid, lang, code):
    box = {}

    def run():
        box["resp"] = base.post(port, token, sid, pid, lang, code, UID, UNAME)

    t = threading.Thread(target=run)
    t.start()
    return t, box


def run_poll(port, token, pid, lang, code, limits=(6, 7, 1)):
    sid = insert(pid, lang, code)
    t, box = post_async(port, token, sid, pid, lang, code)
    seen = []
    t0 = time.time()
    while True:
        st = base.mysql("hoj", "SELECT status FROM judge WHERE submit_id={};".format(sid)).strip()
        if st and (not seen or seen[-1] != st):
            seen.append(st)
        if not t.is_alive():
            break
        if time.time() - t0 > 30:
            break
        time.sleep(0.02)
    t.join()
    st = base.mysql("hoj", "SELECT status FROM judge WHERE submit_id={};".format(sid)).strip()
    if st and (not seen or seen[-1] != st):
        seen.append(st)
    return sid, seen, box.get("resp")


def main():
    global UID, UNAME
    UID, UNAME = base.mysql("hoj", "SELECT uuid,username FROM user_info WHERE username='admin' LIMIT 1;").split("\t")
    jt = base.java_token()
    baseline = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
    print("基线 MAX(submit_id)={}".format(baseline))
    created = []
    mismatch = 0
    try:
        # B3：OLE
        print("\n== OLE 提示文案 ==")
        sids = []
        for port, token in ((base.JAVA_URL_PORT, jt), (base.GO_URL_PORT, base.GO_TOKEN)):
            sid = insert(1002, "C++", OLE_CODE)
            created.append(sid)
            sids.append(sid)
            base.post(port, token, sid, 1002, "C++", OLE_CODE, UID, UNAME)
        jj, jc = base.fetch(sids[0])
        gj, gc = base.fetch(sids[1])
        d = base.diff_judge(jj, gj)
        if len(jc) == len(gc):
            for a, b in zip(jc, gc):
                d.extend(base.diff_case(a, b))
        else:
            d.append("case 数")
        print("java judge={} cases={}".format(jj, jc))
        print("go   judge={} cases={}".format(gj, gc))
        if d:
            mismatch += 1
            print("!! " + "; ".join(d))
        else:
            print("一致")

        # B4：过程状态
        print("\n== COMPILING → JUDGING ==")
        results = {}
        for name, port, token in (("java", base.JAVA_URL_PORT, jt), ("go", base.GO_URL_PORT, base.GO_TOKEN)):
            sid, seen, resp = run_poll(port, token, 1002, "Java", SLOW_CODE)
            created.append(sid)
            jj, jc = base.fetch(sid)
            results[name] = (seen, jj)
            print("{} status 序列={} final={} resp={}".format(name, seen, jj, resp))
        sj, gj = results["java"], results["go"]
        ok = all(x in sj[0] for x in ("6", "7")) and all(x in gj[0] for x in ("6", "7"))
        # 6 必须早于 7
        ok = ok and sj[0].index("6") < sj[0].index("7") and gj[0].index("6") < gj[0].index("7")
        ok = ok and sj[0][-1] == gj[0][-1] == "1"
        if not ok:
            mismatch += 1
            print("!! 过程状态不符合预期")
        else:
            print("过程状态：一致")

        # B4：取消保护
        print("\n== 取消保护 ==")
        for name, port, token in (("java", base.JAVA_URL_PORT, jt), ("go", base.GO_URL_PORT, base.GO_TOKEN)):
            sid = insert(1002, "C++", OLE_CODE)
            created.append(sid)
            base.mysql("hoj", "UPDATE judge SET status=-4 WHERE submit_id={};".format(sid))
            resp = base.post(port, token, sid, 1002, "C++", OLE_CODE, UID, UNAME)
            st = base.mysql("hoj", "SELECT status FROM judge WHERE submit_id={};".format(sid)).strip()
            n = base.mysql("hoj", "SELECT COUNT(*) FROM judge_case WHERE submit_id={};".format(sid)).strip()
            print("{} 取消后 status={} judge_case={} resp={}".format(name, st, n, resp))
            if st != "-4" or n != "0":
                mismatch += 1
                print("!! 取消保护失败")
    finally:
        delete(created)
        after = int(base.mysql("hoj", "SELECT IFNULL(MAX(submit_id),0) FROM judge;").strip())
        print("\n清理完成，MAX(submit_id)={}（基线 {}）；不一致 {}".format(after, baseline, mismatch))
    return 0 if mismatch == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
