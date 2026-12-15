#!/usr/bin/env python3
# -*- coding: utf-8 -*-

"""Android 工具箱核心回归测试：路径、版本与品牌资源。"""

import os
import sys
import tempfile
import unittest
import unittest.mock

_ANDROID_DIR = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
if _ANDROID_DIR not in sys.path:
    sys.path.insert(0, _ANDROID_DIR)

from toolbox.core import paths
from toolbox.core.logo_generator import brand_svgs, load_shapes
from toolbox.core import version_manager
from toolbox.core.version_manager import get_current_version, inspect_versions


class PathsTest(unittest.TestCase):
    def test_root_markers(self):
        for name in ("android", "rust"):
            self.assertTrue(os.path.isdir(os.path.join(paths.ROOT_DIR, name)), name)
        self.assertTrue(os.path.isdir(paths.ANDROID_APP_DIR))
        self.assertTrue(os.path.isfile(paths.BRAND_XML))
        self.assertEqual(paths.resolve("android/app"), os.path.join(paths.ROOT_DIR, "android", "app"))
        self.assertEqual(paths.resolve(""), paths.ROOT_DIR)


class VersionTest(unittest.TestCase):
    def test_single_source_of_truth(self):
        items = inspect_versions()
        sources = [item for item in items if item["kind"] == "source"]
        self.assertEqual(len(sources), 1, "Android 端只应有一份版本字面量")
        self.assertEqual("android/app/pubspec.yaml", sources[0]["rel_path"])
        self.assertTrue(sources[0]["exists"])
        self.assertEqual(get_current_version(), sources[0]["version"])

    def test_build_number_is_monotonic(self):
        self.assertEqual(version_manager.build_number("2.2.11"), 20211)
        content = "name: x\nversion: 2.2.11+20211\n"
        new_content, changed = version_manager.pubspec_with_version(content, "2.2.10")
        self.assertTrue(changed)
        self.assertIn("version: 2.2.10+20211", new_content, "构建号只增不减")

    def test_sync_writes_pubspec_and_dry_run_writes_nothing(self):
        with tempfile.TemporaryDirectory() as root:
            pubspec = os.path.join(root, "pubspec.yaml")
            with open(pubspec, "w", encoding="utf-8") as handle:
                handle.write("name: diting\nversion: 2.9.2+20902\n")
            target = [{
                "group": "android",
                "name": "Android 客户端",
                "path": pubspec,
                "format": "pubspec",
                "note": "",
            }]
            with unittest.mock.patch.object(version_manager, "source_targets", lambda: target):
                preview = version_manager.sync_version("2.9.3", dry_run=True)
                self.assertTrue(preview["success"])
                with open(pubspec, encoding="utf-8") as handle:
                    self.assertIn("2.9.2+20902", handle.read(), "dry-run 不得修改文件")

                applied = version_manager.sync_version("2.9.3")
                self.assertTrue(applied["success"])
                with open(pubspec, encoding="utf-8") as handle:
                    self.assertIn("version: 2.9.3+20903", handle.read())


class LogoTest(unittest.TestCase):
    def test_brand_svgs(self):
        palettes = brand_svgs()
        self.assertEqual(set(palettes), {"light", "dark", "source"})
        for mode in ("light", "dark"):
            self.assertIn("<svg", palettes[mode]["svg"])
            self.assertTrue(palettes[mode]["background"].startswith("#"))

    def test_brand_vector_is_parseable(self):
        shapes, view_box = load_shapes({"background": "#FAF8F9", "foreground": "#007AFE"})
        self.assertGreater(len(shapes), 0)
        self.assertEqual(len(view_box), 4)


if __name__ == "__main__":
    unittest.main(verbosity=2)
