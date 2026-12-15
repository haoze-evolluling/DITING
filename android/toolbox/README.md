# Android 移动端工具箱

仅包含 Android 端专属的开发能力，不依赖仓库外代码：

- `core/version_manager.py`：维护 `android/app/pubspec.yaml` 的版本号与单调递增构建号。
- `core/logo_generator.py`：由品牌矢量源导出 Flutter 展示图标、启动器位图与 Android 12+ 启动卡矢量。
- `core/adguard_launcher_export.py`：导出 AdGuard 备用启动图标（位图与自适应图标 XML）。

## 使用

在 `android/` 目录执行，图标导出需要安装 Pillow：

```bash
pip install -r toolbox/requirements.txt
python -m toolbox.core.version_manager --show
python -m toolbox.core.version_manager 2.9.3
python -m toolbox.core.logo_generator
python -m toolbox.core.adguard_launcher_export
```

应用内「网络工具箱」位于 `android/app/lib/pages/tools/`，与这里的开发者脚本相互独立。
