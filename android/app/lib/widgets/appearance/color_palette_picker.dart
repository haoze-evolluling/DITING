// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
library;

import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:material_ui/material_ui.dart';

class ColorPalettePicker extends StatefulWidget {
  const ColorPalettePicker({super.key, required this.controller});

  final ValueNotifier<Color> controller;

  @override
  State<ColorPalettePicker> createState() => _ColorPalettePickerState();
}

class _ColorPalettePickerState extends State<ColorPalettePicker> {
  static const _thickness = 20.0;
  static const _radius = 4.0;
  static const _padding = 8.0;

  final _renderBoxKey = GlobalKey();
  bool _isSquare = false;
  bool _isTrack = false;
  late double _hue;
  late double _saturation;
  late double _value;

  Color get _color => widget.controller.value;

  HSVColor get _hsv => HSVColor.fromColor(_color);

  @override
  void initState() {
    super.initState();
    final hsv = _hsv;
    _hue = hsv.hue;
    _saturation = hsv.saturation;
    _value = hsv.value;
    widget.controller.addListener(_onControllerChanged);
  }

  void _onControllerChanged() {
    if (!mounted) return;
    final hsv = _hsv;
    if (hsv.hue != _hue ||
        hsv.saturation != _saturation ||
        hsv.value != _value) {
      setState(() {
        _hue = hsv.hue;
        _saturation = hsv.saturation;
        _value = hsv.value;
      });
    }
  }

  @override
  void didUpdateWidget(ColorPalettePicker oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller != widget.controller) {
      oldWidget.controller.removeListener(_onControllerChanged);
      widget.controller.addListener(_onControllerChanged);
      _onControllerChanged();
    }
  }

  void _handleChange() {
    widget.controller.value = HSVColor.fromAHSV(
      _color.a,
      _hue,
      _saturation,
      _value,
    ).toColor();
  }

  @override
  void dispose() {
    widget.controller.removeListener(_onControllerChanged);
    super.dispose();
  }

  double _trackRadius(Size size) =>
      math.min(size.width, size.height) / 2 - _thickness;

  static double _squareRadius(double radius, double trackSquarePadding) =>
      (radius - trackSquarePadding) / math.sqrt(2);

  void _onStart(Offset offset) {
    final renderBox =
        _renderBoxKey.currentContext!.findRenderObject()! as RenderBox;
    final size = renderBox.size;
    final radius = _trackRadius(size);
    final radiusOuter = radius + _thickness;
    final squareRadius = _squareRadius(radius, _padding);
    final start = renderBox.localToGlobal(Offset.zero);
    final center = Offset(size.width / 2, size.height / 2);
    final vector = offset - start - center;
    final length = _Computer.vectorLength(vector);
    _isSquare =
        vector.dx.abs() < squareRadius && vector.dy.abs() < squareRadius;
    _isTrack = length >= radius && length <= radiusOuter;
    if (_isSquare) {
      _saturation = _Computer.vectorToSaturation(
        vector.dx,
        squareRadius,
      ).clamp(0.0, 1.0);
      _value = _Computer.vectorToValue(
        vector.dy,
        squareRadius,
      ).clamp(0.0, 1.0);
      _handleChange();
    } else if (_isTrack) {
      _hue = _Computer.vectorToHue(vector);
      _handleChange();
    } else {
      _isTrack = false;
      _isSquare = false;
    }
  }

  void _onUpdate(Offset offset) {
    final renderBox =
        _renderBoxKey.currentContext!.findRenderObject()! as RenderBox;
    final size = renderBox.size;
    final radius = _trackRadius(size);
    final squareRadius = _squareRadius(radius, _padding);
    final start = renderBox.localToGlobal(Offset.zero);
    final center = Offset(size.width / 2, size.height / 2);
    final vector = offset - start - center;
    if (_isSquare) {
      _isTrack = false;
      _saturation = _Computer.vectorToSaturation(
        vector.dx,
        squareRadius,
      ).clamp(0.0, 1.0);
      _value = _Computer.vectorToValue(
        vector.dy,
        squareRadius,
      ).clamp(0.0, 1.0);
      _handleChange();
    } else if (_isTrack) {
      _isSquare = false;
      _hue = _Computer.vectorToHue(vector);
      _handleChange();
    } else {
      _isTrack = false;
      _isSquare = false;
    }
  }

  void _onEnd() {
    _isTrack = false;
    _isSquare = false;
  }

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder(
      valueListenable: widget.controller,
      builder: (_, _, _) {
        return GestureDetector(
          dragStartBehavior: DragStartBehavior.down,
          onVerticalDragDown: (details) => _onStart(details.globalPosition),
          onVerticalDragUpdate: (details) => _onUpdate(details.globalPosition),
          onHorizontalDragUpdate: (details) =>
              _onUpdate(details.globalPosition),
          onVerticalDragEnd: (_) => _onEnd(),
          onHorizontalDragEnd: (_) => _onEnd(),
          onTapUp: (_) => _onEnd(),
          child: SizedBox(
            key: _renderBoxKey,
            child: MouseRegion(
              cursor: WidgetStateMouseCursor.clickable,
              child: Stack(
                fit: StackFit.expand,
                children: [
                  RepaintBoundary(
                    child: CustomPaint(
                      painter: _ShadePainter(
                        colorHue: _hue,
                        colorSaturation: _saturation,
                        colorValue: _value,
                        thickness: _thickness,
                        padding: _padding,
                        trackBorderRadius: _radius,
                      ),
                    ),
                  ),
                  CustomPaint(
                    painter: _ShadeThumbPainter(
                      colorSaturation: _saturation,
                      colorValue: _value,
                      thickness: _thickness,
                      padding: _padding,
                    ),
                  ),
                  RepaintBoundary(
                    child: CustomPaint(
                      painter: _TrackPainter(
                        thickness: _thickness,
                        ticks: 360,
                      ),
                    ),
                  ),
                  CustomPaint(
                    painter: _TrackThumbPainter(
                      colorHue: _hue,
                      thickness: _thickness,
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }
}

class _ShadePainter extends CustomPainter {
  const _ShadePainter({
    required this.colorHue,
    required this.colorSaturation,
    required this.colorValue,
    required this.thickness,
    required this.padding,
    required this.trackBorderRadius,
  });

  final double colorHue;
  final double colorSaturation;
  final double colorValue;
  final double thickness;
  final double padding;
  final double trackBorderRadius;

  static double _trackRadius(Size size, double trackWidth) =>
      math.min(size.width, size.height) / 2 - trackWidth / 2;

  static double _squareRadius(
    double radius,
    double trackWidth,
    double padding,
  ) => (radius - trackWidth / 2 - padding) / math.sqrt(2);

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = _trackRadius(size, thickness);
    final squareRadius = _squareRadius(radius, thickness, padding);
    final rectBox = Rect.fromLTWH(
      center.dx - squareRadius,
      center.dy - squareRadius,
      squareRadius * 2,
      squareRadius * 2,
    );
    final rRect = RRect.fromRectAndRadius(
      rectBox,
      Radius.circular(trackBorderRadius),
    );
    final horizontal = LinearGradient(
      colors: [
        Colors.white,
        HSVColor.fromAHSV(1, colorHue, 1, 1).toColor(),
      ],
    ).createShader(rectBox);
    canvas.drawRRect(
      rRect,
      Paint()
        ..style = PaintingStyle.fill
        ..shader = horizontal,
    );
    final vertical = const LinearGradient(
      begin: Alignment.topCenter,
      end: Alignment.bottomCenter,
      colors: [Colors.transparent, Colors.black],
    ).createShader(rectBox);
    canvas.drawRRect(
      rRect,
      Paint()
        ..style = PaintingStyle.fill
        ..shader = vertical,
    );
  }

  @override
  bool shouldRepaint(_ShadePainter oldDelegate) =>
      oldDelegate.thickness != thickness ||
      oldDelegate.padding != padding ||
      oldDelegate.trackBorderRadius != trackBorderRadius ||
      oldDelegate.colorHue != colorHue ||
      oldDelegate.colorSaturation != colorSaturation ||
      oldDelegate.colorValue != colorValue;
}

class _TrackPainter extends CustomPainter {
  const _TrackPainter({this.ticks = 360, required this.thickness});

  final int ticks;
  final double thickness;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    const rads = 2 * math.pi / 360;
    const step = 1.0;
    const aliasing = 0.5;
    final shortest = math.min(size.width, size.height);
    final rect = Rect.fromCenter(
      center: center,
      width: shortest - thickness,
      height: shortest - thickness,
    );
    for (var i = 0; i < ticks; i++) {
      final start = (i - aliasing) * rads;
      final end = (i + step) * rads;
      canvas.drawArc(
        rect,
        start,
        start - end,
        false,
        Paint()
          ..color = HSVColor.fromAHSV(1, i.toDouble(), 1, 1).toColor()
          ..style = PaintingStyle.stroke
          ..strokeWidth = thickness,
      );
    }
  }

  @override
  bool shouldRepaint(_TrackPainter oldDelegate) =>
      oldDelegate.thickness != thickness || oldDelegate.ticks != ticks;
}

class _ShadeThumbPainter extends CustomPainter {
  const _ShadeThumbPainter({
    required this.colorSaturation,
    required this.colorValue,
    required this.thickness,
    required this.padding,
  });

  final double colorSaturation;
  final double colorValue;
  final double thickness;
  final double padding;

  static double _trackRadius(Size size, double thickness) =>
      math.min(size.width, size.height) / 2 - thickness / 2;

  static double _squareRadius(
    double radius,
    double thickness,
    double trackSquarePadding,
  ) => (radius - thickness / 2 - trackSquarePadding) / math.sqrt(2);

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = _trackRadius(size, thickness);
    final squareRadius = _squareRadius(radius, thickness, padding);
    final black = Paint()
      ..color = Colors.black
      ..strokeWidth = 5
      ..style = PaintingStyle.stroke;
    final white = Paint()
      ..color = Colors.white
      ..strokeWidth = 3
      ..style = PaintingStyle.stroke;
    final paletteX = _Computer.saturationToVector(
      colorSaturation,
      squareRadius,
      center.dx,
    );
    final paletteY = _Computer.valueToVector(
      colorValue,
      squareRadius,
      center.dy,
    );
    final thumb = Offset(paletteX, paletteY);
    canvas.drawCircle(thumb, 12, black);
    canvas.drawCircle(thumb, 12, white);
  }

  @override
  bool shouldRepaint(_ShadeThumbPainter oldDelegate) =>
      oldDelegate.thickness != thickness ||
      oldDelegate.colorSaturation != colorSaturation ||
      oldDelegate.colorValue != colorValue ||
      oldDelegate.padding != padding;
}

class _TrackThumbPainter extends CustomPainter {
  const _TrackThumbPainter({required this.colorHue, required this.thickness});

  final double colorHue;
  final double thickness;

  static double _trackRadius(Size size, double thickness) =>
      math.min(size.width, size.height) / 2 - thickness / 2;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = _trackRadius(size, thickness);
    final black = Paint()
      ..color = Colors.black
      ..strokeWidth = 5
      ..style = PaintingStyle.stroke;
    final white = Paint()
      ..color = Colors.white
      ..strokeWidth = 3
      ..style = PaintingStyle.stroke;
    final track = _Computer.hueToVector(
      (colorHue + 360.0) * math.pi / 180.0,
      radius,
      center,
    );
    canvas.drawCircle(track, thickness / 2 + 4, black);
    canvas.drawCircle(track, thickness / 2 + 4, white);
  }

  @override
  bool shouldRepaint(_TrackThumbPainter oldDelegate) =>
      oldDelegate.thickness != thickness || oldDelegate.colorHue != colorHue;
}

class _Computer {
  static double vectorLength(Offset vector) =>
      math.sqrt(vector.dx * vector.dx + vector.dy * vector.dy);

  static double vectorToHue(Offset vector) =>
      ((math.atan2(vector.dy, vector.dx)) * 180.0 / math.pi + 360.0) % 360.0;

  static double vectorToSaturation(double vectorX, double squareRadius) =>
      vectorX * 0.5 / squareRadius + 0.5;

  static double vectorToValue(double vectorY, double squareRadius) =>
      0.5 - vectorY * 0.5 / squareRadius;

  static Offset hueToVector(double hue, double radius, Offset center) =>
      Offset(
        math.cos(hue) * radius + center.dx,
        math.sin(hue) * radius + center.dy,
      );

  static double saturationToVector(
    double saturation,
    double squareRadius,
    double centerX,
  ) => (saturation - 0.5) * squareRadius / 0.5 + centerX;

  static double valueToVector(
    double value,
    double squareRadius,
    double centerY,
  ) => (0.5 - value) * squareRadius / 0.5 + centerY;
}
