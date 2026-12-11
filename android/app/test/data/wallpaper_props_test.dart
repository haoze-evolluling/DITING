import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  test('壁纸默认值：关闭、清晰效果、自动参数', () {
    const props = WallpaperProps();
    expect(props.enabled, isFalse);
    expect(props.file, isNull);
    expect(props.effect, WallpaperEffect.clear);
    expect(props.legible, isTrue);
    expect(props.focusX, 0.5);
    expect(props.focusY, 0.5);
    expect(props.isAdjusted, isFalse);
  });

  test('壁纸 JSON 往返保留调节与历史', () {
    const props = WallpaperProps(
      file: 'a.jpg',
      enabled: true,
      effect: WallpaperEffect.blur,
      fade: 0.3,
      blur: 8,
      title: 0.4,
      opacity: 0.7,
      legible: false,
      focusX: 0.25,
      focusY: 0.75,
      separate: true,
      history: [WallpaperProps(file: 'b.jpg')],
    );
    final decoded = WallpaperProps.fromJson(props.toJson());
    expect(decoded, props);
  });

  test('壁纸历史：切换、隐藏与删除当前', () {
    const props = WallpaperProps();
    final first = props.showFile('a.jpg');
    final second = first.showFile('b.jpg');
    expect(second.file, 'b.jpg');
    expect(second.files, {'a.jpg', 'b.jpg'});
    expect(second.history.map((item) => item.file), ['a.jpg']);

    final hidden = second.hide();
    expect(hidden.enabled, isFalse);
    expect(hidden.file, 'b.jpg');

    final deleted = second.forget('b.jpg');
    expect(deleted.file, 'a.jpg');
    expect(deleted.enabled, isTrue);
    expect(deleted.files, {'a.jpg'});

    final empty = deleted.forget('a.jpg');
    expect(empty.file, isNull);
    expect(empty.enabled, isFalse);
    expect(empty.files, isEmpty);
  });

  test('壁纸历史最多保留上限张数', () {
    var props = const WallpaperProps();
    for (var i = 0; i < maxWallpaperImages + 3; i++) {
      props = props.showFile('$i.jpg');
    }
    expect(props.files.length, maxWallpaperImages);
    expect(props.history.length, maxWallpaperImages - 1);
    expect(props.file, '${maxWallpaperImages + 2}.jpg');
  });

  test('坏 JSON 或未知效果安全回退', () {
    final decoded = WallpaperProps.fromJson({
      'file': ' a.jpg ',
      'effect': 'unknown',
      'blur': 999,
      'focusX': 4,
      'legible': 'yes',
      'history': 'bad',
    });
    expect(decoded.file, 'a.jpg');
    expect(decoded.effect, WallpaperEffect.clear);
    expect(decoded.blur, maxWallpaperBlur);
    expect(decoded.focusX, 1);
    expect(decoded.legible, isTrue);
    expect(decoded.history, isEmpty);
  });

  test('取景框在源图内居中', () {
    final rect = wallpaperSourceRect(
      const Size(1000, 2000),
      const Size(1000, 1000),
      const Offset(0.5, 0.5),
    );
    expect(rect, const Rect.fromLTWH(0, 500, 1000, 1000));
  });
}
