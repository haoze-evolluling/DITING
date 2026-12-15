#!/usr/bin/env python3
# -*- coding: utf-8 -*-

"""谛听 (DITING) Android 客户端版本号管理。

`android/app/pubspec.yaml` 是 Android 端唯一的版本字面量，格式为
`version: X.Y.Z+N`；构建号 `N` 由语义化版本按 major*10000+minor*100+patch
推导且只增不减，避免系统把新包当成降级包。

用法（在 `android/` 目录执行）：
    python -m toolbox.core.version_manager --show
    python -m toolbox.core.version_manager 2.9.3
    python -m toolbox.core.version_manager 2.9.3 --dry-run
    python -m toolbox.core.version_manager 2.9.3 --commit
"""

import argparse
import os
import re
import subprocess
import sys
from typing import Callable, Dict, List, Optional, Tuple

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8")

try:
    from .paths import ANDROID_PUBSPEC, ROOT_DIR
    from .paths import relative as rel_path
except ImportError:
    sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
    from toolbox.core.paths import ANDROID_PUBSPEC, ROOT_DIR  # type: ignore[no-redef]
    from toolbox.core.paths import relative as rel_path  # type: ignore[no-redef]

GROUP_ANDROID = "android"
ALL_GROUPS = (GROUP_ANDROID,)

_PUBSPEC_VERSION_RE = re.compile(r"(?m)^(version:\s*)([^\s+#]+)(?:\+(\d+))?")
_PLAIN_VERSION_RE = re.compile(r"^\s*v?(\d+\.\d+\.\d+)(?:\+(\d+))?\s*$")
_SEMVER_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def build_number(version: str) -> Optional[int]:
    """由语义化版本推导构建号：major*10000 + minor*100 + patch。"""
    m = _SEMVER_RE.match(version.strip())
    if not m:
        return None
    major, minor, patch = (int(part) for part in m.groups())
    return major * 10000 + minor * 100 + patch


def source_targets() -> List[Dict[str, str]]:
    """存版本字面量的文件（Android 仅一份真源）。"""
    return [
        {
            "group": GROUP_ANDROID,
            "name": "Android 客户端",
            "path": ANDROID_PUBSPEC,
            "format": "pubspec",
            "note": "构建号由语义化版本自动推导并保持只增不减",
        },
    ]


def read_file(path: str) -> str:
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        return f.read()


def write_file(path: str, content: str) -> None:
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(content)


def parse_version_text(content: str) -> Tuple[str, Optional[int]]:
    """从 pubspec 文本里取出 version 行的 (版本名, 构建号)。"""
    for line in content.splitlines():
        text = line.strip()
        if not text or text.startswith("#"):
            continue
        if text.startswith("version:"):
            text = text[len("version:"):].strip()
        text = text.split("#", 1)[0].strip()
        m = _PLAIN_VERSION_RE.match(text)
        if m:
            code = int(m.group(2)) if m.group(2) else None
            return m.group(1), code
    return "", None


def get_version(path: str = ANDROID_PUBSPEC) -> Tuple[str, Optional[int]]:
    if not os.path.exists(path):
        return "", None
    return parse_version_text(read_file(path))


def pubspec_with_version(content: str, version: str) -> Tuple[str, bool]:
    """把 pubspec 的 version 行改成 `version: <name>+<构建号>`。

    构建号按 major*10000+minor*100+patch 推导，并且只增不减，
    避免系统把新包当成降级包。
    """
    m = _PUBSPEC_VERSION_RE.search(content)
    if not m:
        return content, False
    derived = build_number(version) or 0
    old_code = int(m.group(3)) if m.group(3) else 0
    final_code = max(derived, old_code)
    suffix = f"+{final_code}" if final_code > 0 else ""
    new_content = content[: m.start()] + f"{m.group(1)}{version}{suffix}" + content[m.end():]
    return new_content, new_content != content


def inspect_versions(groups: Optional[List[str]] = None) -> List[Dict[str, object]]:
    """列出 Android 客户端当前版本状态。"""
    items: List[Dict[str, object]] = []
    for target in source_targets():
        version, code = get_version(target["path"])
        items.append(
            {
                "name": target["name"],
                "rel_path": rel_path(target["path"]),
                "version": version,
                "build_number": code,
                "kind": "source",
                "group": target["group"],
                "note": target["note"],
                "hardcoded": None,
                "exists": os.path.exists(target["path"]),
            }
        )
    return items


def get_current_version(groups: Optional[List[str]] = None) -> str:
    """当前 Android 客户端版本号。"""
    version, _ = get_version(ANDROID_PUBSPEC)
    return version or "0.0.0"


def sync_version(
    target_version: str,
    dry_run: bool = False,
    commit: bool = False,
    on_log: Optional[Callable[[str, str], None]] = None,
    groups: Optional[List[str]] = None,
) -> dict:
    """写入 Android pubspec 版本号（构建号只增不减）。"""
    target_ver = (target_version or "").strip().lstrip("v")
    if not _SEMVER_RE.match(target_ver):
        return {"success": False, "message": f"版本号需形如 2.2.11，收到: {target_version!r}"}

    def _log(level: str, message: str) -> None:
        if on_log:
            on_log(level, message)
        else:
            print(f"[{level.upper()}] {message}")

    _log("info", f"开始同步 Android 版本号至 v{target_ver}（预览={dry_run}）")

    modified: List[str] = []
    for target in source_targets():
        path = target["path"]
        rel = rel_path(path)
        if not os.path.exists(path):
            _log("warn", f"跳过不存在的文件: {rel}")
            continue
        old_content = read_file(path)
        new_content, changed = pubspec_with_version(old_content, target_ver)
        if not changed:
            version, code = parse_version_text(old_content)
            _log("info", f"{target['name']} 已是 v{version}（构建号 {code}），无需修改: {rel}")
            continue
        modified.append(rel)
        if dry_run:
            _log("info", f"[预览] 将修改 {target['name']}: {rel}")
            continue
        write_file(path, new_content)
        _log("info", f"[已更新] {target['name']}: {rel}")

    if commit and not dry_run and modified:
        for rel in modified:
            subprocess.run(["git", "-C", ROOT_DIR, "add", "--", rel], capture_output=True)
        message = f"chore(release): 版本号更新至 v{target_ver}"
        p = subprocess.run(
            ["git", "-C", ROOT_DIR, "commit", "-m", message],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if p.returncode == 0:
            _log("info", f"Git 提交成功: {message}")
        else:
            _log("warn", f"Git 提交输出: {p.stdout.strip() or p.stderr.strip()}")

    _log("info", f"版本号同步完成，共影响 {len(modified)} 个文件。")
    return {
        "success": True,
        "target_version": target_ver,
        "modified_files": modified,
        "groups": [GROUP_ANDROID],
        "dry_run": dry_run,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="谛听 Android 客户端版本号管理（真源: android/app/pubspec.yaml）")
    parser.add_argument("version", nargs="?", default=None, help="目标版本号 (如 2.9.3)")
    parser.add_argument("-s", "--show", action="store_true", help="查看当前版本与构建号")
    parser.add_argument("-d", "--dry-run", action="store_true", help="试运行：只打印将改动的文件，不落盘")
    parser.add_argument("-c", "--commit", action="store_true", help="同步后自动 Git 提交")
    args = parser.parse_args()

    if args.show or not args.version:
        print("=" * 74)
        print("  谛听 (DITING) Android 客户端版本状态（真源: android/app/pubspec.yaml）")
        print("=" * 74)
        for item in inspect_versions():
            print(f"  [真源] {item['name']:<14} : {item['version']} ({item['rel_path']})")
            print(f"           └ {item['note']}，构建号 {item['build_number']}")
        print("=" * 74)
        sys.exit(0)

    res = sync_version(
        args.version,
        dry_run=args.dry_run,
        commit=args.commit,
    )
    sys.exit(0 if res["success"] else 1)


if __name__ == "__main__":
    main()
