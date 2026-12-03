#!/usr/bin/env python3
# -*- coding: utf-8 -*-

"""Inno Setup 7 编译器探测与按需安装。

与 Nexus 桌面端保持同一策略：优先使用已安装的 ISCC；缺失时下载固定版本
Inno Setup 7.1.1（SHA-256 校验），以当前用户身份静默安装到 `desktop/.tools`，
不写入系统目录，也不要求管理员权限。
"""

import hashlib
import os
import shutil
import subprocess
import sys
import time
import urllib.request
from typing import Callable, List, Optional

try:
    from .paths import INNO_SETUP_DIR, TOOLS_DIR
except ImportError:  # 兼容以脚本方式单独运行
    from paths import INNO_SETUP_DIR, TOOLS_DIR

INNO_VERSION = "7.1.1"
INNO_URL = "https://github.com/jrsoftware/issrc/releases/download/is-7_1_1/innosetup-7.1.1-x64.exe"
INNO_SHA256 = "8a5a6711c3766a6e5fb74f280ba0e3551e719ce94538d901fdbd1f8f9920b3f0"
INNO_INSTALLER = os.path.join(TOOLS_DIR, f"innosetup-{INNO_VERSION}-x64.exe")
INNO_LOCAL_ISCC = os.path.join(INNO_SETUP_DIR, "ISCC.exe")


def _log(on_log: Optional[Callable[[str, str], None]], level: str, message: str) -> None:
    if on_log:
        on_log(level, message)
    else:
        print(f"[{level.upper()}] {message}")


def _sha256(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _candidate_paths() -> List[str]:
    program_files_x86 = os.environ.get("ProgramFiles(x86)", r"C:\Program Files (x86)")
    program_files = os.environ.get("ProgramFiles", r"C:\Program Files")
    local_appdata = os.environ.get("LOCALAPPDATA", "")
    candidates = [
        os.environ.get("INNO_SETUP_ISCC", ""),
        INNO_LOCAL_ISCC,
        os.path.join(program_files_x86, "Inno Setup 7", "ISCC.exe"),
        os.path.join(program_files, "Inno Setup 7", "ISCC.exe"),
        os.path.join(local_appdata, "Programs", "Inno Setup 7", "ISCC.exe") if local_appdata else "",
    ]
    return [path for path in candidates if path]


def find_iscc() -> Optional[str]:
    """返回可用的 ISCC.exe 路径，未安装时返回 None。"""
    for path in _candidate_paths():
        if os.path.isfile(path):
            return path
    return None


def _download(url: str, dest: str, on_log: Optional[Callable[[str, str], None]]) -> bool:
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    part = dest + ".part"
    request = urllib.request.Request(url, headers={"User-Agent": "DITING-Build"})
    for attempt in range(1, 4):
        try:
            _log(on_log, "info", f"正在下载 Inno Setup {INNO_VERSION}（第 {attempt}/3 次）...")
            with urllib.request.urlopen(request, timeout=60) as response, open(part, "wb") as handle:
                shutil.copyfileobj(response, handle)
            os.replace(part, dest)
            return True
        except Exception as exc:  # 网络错误重试，最终失败交由调用方处理
            _log(on_log, "warn", f"下载失败: {exc}")
            try:
                if os.path.exists(part):
                    os.remove(part)
            except OSError:
                pass
            time.sleep(1.5 * attempt)
    return False


def ensure_iscc(
    on_log: Optional[Callable[[str, str], None]] = None,
    is_cancelled: Optional[Callable[[], bool]] = None,
) -> Optional[str]:
    """返回 ISCC.exe 路径；缺失时自动下载并安装 Inno Setup 7。"""
    existing = find_iscc()
    if existing:
        return existing

    cancelled = is_cancelled or (lambda: False)
    if cancelled():
        return None

    if not os.path.exists(INNO_INSTALLER) or _sha256(INNO_INSTALLER) != INNO_SHA256:
        if not _download(INNO_URL, INNO_INSTALLER, on_log):
            return None
        actual = _sha256(INNO_INSTALLER)
        if actual != INNO_SHA256:
            _log(on_log, "error", f"Inno Setup 安装包校验失败（期望 {INNO_SHA256}，实际 {actual}）。")
            try:
                os.remove(INNO_INSTALLER)
            except OSError:
                pass
            return None

    if cancelled():
        return None

    _log(on_log, "info", f"正在安装 Inno Setup {INNO_VERSION} 到 {INNO_SETUP_DIR} ...")
    try:
        result = subprocess.run(
            [
                INNO_INSTALLER,
                "/VERYSILENT",
                "/SUPPRESSMSGBOXES",
                "/NORESTART",
                "/SP-",
                "/CURRENTUSER",
                "/NOICONS",
                f"/DIR={INNO_SETUP_DIR}",
            ],
            check=False,
            creationflags=subprocess.CREATE_NO_WINDOW if sys.platform == "win32" else 0,
        )
    except Exception as exc:
        _log(on_log, "error", f"启动 Inno Setup 安装程序失败: {exc}")
        return None

    if result.returncode not in (0, 3010):
        _log(on_log, "error", f"Inno Setup 安装程序退出码异常: {result.returncode}")
        return None
    if not os.path.isfile(INNO_LOCAL_ISCC):
        _log(on_log, "error", "Inno Setup 安装完成后未找到 ISCC.exe。")
        return None
    return INNO_LOCAL_ISCC
