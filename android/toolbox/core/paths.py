#!/usr/bin/env python3
# -*- coding: utf-8 -*-

"""谛听 (DITING) Android 工具箱路径单一真源。

工具箱的每个模块都从仓库根推导路径，所有资源均位于本仓库的 `android/` 目录下，
不依赖其他代码仓库。
"""

import os
from typing import Optional

_CORE_DIR = os.path.dirname(os.path.abspath(__file__))
TOOLBOX_DIR = os.path.dirname(_CORE_DIR)
ANDROID_DIR = os.path.dirname(TOOLBOX_DIR)
ROOT_DIR = os.path.dirname(ANDROID_DIR)

ANDROID_APP_DIR = os.path.join(ANDROID_DIR, "app")
ANDROID_PUBSPEC = os.path.join(ANDROID_APP_DIR, "pubspec.yaml")
APP_ASSETS_DIR = os.path.join(ANDROID_APP_DIR, "assets")
ANDROID_RES_DIR = os.path.join(ANDROID_APP_DIR, "android", "app", "src", "main", "res")

BRAND_DIR = os.path.join(TOOLBOX_DIR, "assets", "brand")
BRAND_XML = os.path.join(BRAND_DIR, "ic_splash_squircle_logo.xml")


def resolve(path: Optional[str]) -> str:
    """把用户输入解析为绝对路径；相对路径一律以仓库根为基准。"""
    if not path:
        return ROOT_DIR
    expanded = os.path.expanduser(str(path).strip())
    if not os.path.isabs(expanded):
        expanded = os.path.join(ROOT_DIR, expanded)
    return os.path.abspath(expanded)


def relative(path: str) -> str:
    """返回相对仓库根、使用正斜杠的展示路径。"""
    return os.path.relpath(os.path.abspath(path), ROOT_DIR).replace("\\", "/")
