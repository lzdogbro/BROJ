#!/usr/bin/env python3
"""给 Casdoor 源码打「允许中文用户名」补丁。

用法：
    python3 patch-casdoor-cjk.py /path/to/casdoor-src

改动只有一处：util/validation.go 里的两条用户名正则。
    ReUserName            ^[a-zA-Z0-9]+([-._][a-zA-Z0-9]+)*$
    ReUserNameWithEmail   同上（UseEmailAsUsername 组织用）

改成 Unicode 版后，CheckUsername / CheckUsernameWithEmail / CheckUpdateUser
三条路径（注册、管理接口建号、改名）一起放开中文，同时保留：
    - 不能含空格/特殊字符
    - 不能首尾是 - . _
    - 不能连续 - . _
"""
import pathlib
import sys

OLD = '''\tReUserName, _ = regexp.Compile("^[a-zA-Z0-9]+([-._][a-zA-Z0-9]+)*$")
\tReUserNameWithEmail, _ = regexp.Compile(`^([a-zA-Z0-9]+([-._][a-zA-Z0-9]+)*)|([a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})$`) // Add support for email formats'''

NEW = '''\tReUserName, _ = regexp.Compile(`^[\\p{L}\\p{N}]+([-._][\\p{L}\\p{N}]+)*$`) // 卜偌补丁：允许 Unicode 字母/数字（含汉字）
\tReUserNameWithEmail, _ = regexp.Compile(`^([\\p{L}\\p{N}]+([-._][\\p{L}\\p{N}]+)*)|([a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})$`) // 卜偌补丁：同上'''


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    path = pathlib.Path(sys.argv[1]) / "util/validation.go"
    text = path.read_text(encoding="utf-8")
    if "卜偌补丁" in text:
        print("已打过补丁，跳过")
        return
    if text.count(OLD) != 1:
        sys.exit(f"锚点不匹配（出现 {text.count(OLD)} 次），上游源码可能变了，请人工检查")
    path.write_text(text.replace(OLD, NEW), encoding="utf-8")
    print(f"已打补丁: {path}")


if __name__ == "__main__":
    main()
