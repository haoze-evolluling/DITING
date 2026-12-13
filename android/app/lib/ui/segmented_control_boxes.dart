// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:material_ui/material_ui.dart';

/// Paints its child everywhere but under the lens, which [SegmentedControl]
/// draws itself in the chosen weight; a touch still reaches the child under
/// the lens, which a [ClipPath] would refuse while the lens slides.
class OutsideLens extends SingleChildRenderObjectWidget {
  const OutsideLens({
    super.key,
    required this.lens,
    required this.shape,
    required this.repaint,
    super.child,
  });

  final Rect? Function() lens;
  final OutlinedBorder shape;
  final Listenable repaint;

  @override
  RenderObject createRenderObject(BuildContext context) =>
      RenderOutsideLens(lens, shape, repaint);

  @override
  void updateRenderObject(
    BuildContext context,
    RenderOutsideLens renderObject,
  ) {
    renderObject
      ..lens = lens
      ..shape = shape
      ..repaint = repaint;
  }
}

class RenderOutsideLens extends RenderProxyBox {
  RenderOutsideLens(this._lens, this._shape, this._repaint);

  Rect? Function() _lens;

  Rect? Function() get lens => _lens;

  set lens(Rect? Function() value) {
    if (value == _lens) {
      return;
    }
    _lens = value;
    markNeedsPaint();
  }

  OutlinedBorder _shape;

  OutlinedBorder get shape => _shape;

  set shape(OutlinedBorder value) {
    if (value == _shape) {
      return;
    }
    _shape = value;
    markNeedsPaint();
  }

  Listenable _repaint;

  Listenable get repaint => _repaint;

  set repaint(Listenable value) {
    if (value == _repaint) {
      return;
    }
    if (attached) {
      _repaint.removeListener(markNeedsPaint);
      value.addListener(markNeedsPaint);
    }
    _repaint = value;
  }

  @override
  void attach(PipelineOwner owner) {
    super.attach(owner);
    _repaint.addListener(markNeedsPaint);
  }

  @override
  void detach() {
    _repaint.removeListener(markNeedsPaint);
    super.detach();
  }

  @override
  bool get alwaysNeedsCompositing => child != null;

  @override
  void paint(PaintingContext context, Offset offset) {
    if (child == null) {
      return;
    }
    final hole = lens();
    if (hole == null) {
      layer = null;
      super.paint(context, offset);
      return;
    }
    final outside = Path.combine(
      ui.PathOperation.difference,
      Path()
        ..addRect(Rect.fromLTRB(-64, -64, size.width + 64, size.height + 64)),
      shape.getOuterPath(hole),
    );
    layer = context.pushClipPath(
      needsCompositing,
      offset,
      Offset.zero & size,
      outside,
      super.paint,
      oldLayer: layer as ClipPathLayer?,
    );
  }
}
