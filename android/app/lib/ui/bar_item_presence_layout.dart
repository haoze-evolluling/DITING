// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
part of 'bar_item_presence.dart';

class _SlotProbe extends SingleChildRenderObjectWidget {
  const _SlotProbe({required this.onLayout, super.child});

  final ValueChanged<BoxConstraints> onLayout;

  @override
  _RenderSlotProbe createRenderObject(BuildContext context) =>
      _RenderSlotProbe(onLayout);

  @override
  void updateRenderObject(BuildContext context, _RenderSlotProbe renderObject) {
    renderObject.onLayout = onLayout;
  }
}

class _RenderSlotProbe extends RenderProxyBox {
  _RenderSlotProbe(this.onLayout);

  ValueChanged<BoxConstraints> onLayout;

  @override
  void performLayout() {
    onLayout(constraints);
    super.performLayout();
  }
}

typedef _Placement = ({Rect rect, double scale});

/// A lifted item, laid out as its slot would lay it out, so content that
/// changes mid-flight takes its own size rather than the one it lifted with.
///
/// It is placed where its slot rests as it paints, since a sheet resizing with
/// the push moves the slot without laying out the page it is in.
class _LiftedItem extends SingleChildRenderObjectWidget {
  const _LiftedItem({
    required this.rest,
    required this.locate,
    required this.follow,
    required this.slot,
    required this.onSize,
    super.child,
  });

  final Size rest;
  final ValueGetter<_Placement?> locate;
  final Listenable? follow;
  final BoxConstraints? slot;
  final ValueChanged<Size> onSize;

  @override
  _RenderLiftedItem createRenderObject(BuildContext context) =>
      _RenderLiftedItem(
        rest: rest,
        locate: locate,
        follow: follow,
        slot: slot,
        onSize: onSize,
      );

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderLiftedItem renderObject,
  ) {
    renderObject
      ..rest = rest
      ..locate = locate
      ..follow = follow
      ..slot = slot
      ..onSize = onSize;
  }
}

class _RenderLiftedItem extends RenderProxyBox {
  _RenderLiftedItem({
    required Size rest,
    required this.locate,
    required Listenable? follow,
    required BoxConstraints? slot,
    required this.onSize,
  }) : _rest = rest,
       _follow = follow,
       _slot = slot;

  ValueGetter<_Placement?> locate;
  ValueChanged<Size> onSize;
  _Placement? _placement;
  final _transformLayer = LayerHandle<TransformLayer>();

  Size get rest => _rest;
  Size _rest;
  set rest(Size value) {
    if (_rest != value) {
      _rest = value;
      markNeedsLayout();
    }
  }

  Listenable? _follow;
  set follow(Listenable? value) {
    if (identical(value, _follow)) {
      return;
    }
    if (attached) {
      _follow?.removeListener(markNeedsPaint);
      value?.addListener(markNeedsPaint);
    }
    _follow = value;
    markNeedsPaint();
  }

  BoxConstraints? get slot => _slot;
  BoxConstraints? _slot;
  set slot(BoxConstraints? value) {
    if (_slot != value) {
      _slot = value;
      markNeedsLayout();
    }
  }

  @override
  bool get isRepaintBoundary => true;

  @override
  void attach(PipelineOwner owner) {
    super.attach(owner);
    _follow?.addListener(markNeedsPaint);
  }

  @override
  void detach() {
    _follow?.removeListener(markNeedsPaint);
    super.detach();
  }

  @override
  void dispose() {
    _transformLayer.layer = null;
    super.dispose();
  }

  Matrix4 get _transform {
    final (:rect, :scale) = _placement ?? (rect: Rect.zero, scale: 1.0);
    return Matrix4.translationValues(rect.left, rect.top, 0)
      ..scaleByDouble(scale, scale, 1, 1);
  }

  @override
  void performLayout() {
    size = constraints.biggest;
    final child = this.child;
    if (child == null) {
      return;
    }
    child.layout(_slot ?? BoxConstraints.tight(_rest), parentUsesSize: true);
    if (_slot != null) {
      onSize(child.size);
    }
  }

  @override
  void paint(PaintingContext context, Offset offset) {
    final child = this.child;
    if (child == null) {
      return;
    }
    final placement = _placement = locate() ?? _placement;
    if (placement == null || placement.scale == 1) {
      _transformLayer.layer = null;
      context.paintChild(
        child,
        offset + (placement?.rect.topLeft ?? Offset.zero),
      );
      return;
    }
    _transformLayer.layer = context.pushTransform(
      needsCompositing,
      offset,
      _transform,
      (context, offset) => context.paintChild(child, offset),
      oldLayer: _transformLayer.layer,
    );
  }

  @override
  bool hitTestChildren(BoxHitTestResult result, {required Offset position}) {
    final child = this.child;
    if (child == null) {
      return false;
    }
    return result.addWithPaintTransform(
      transform: _transform,
      position: position,
      hitTest: (result, position) => child.hitTest(result, position: position),
    );
  }

  @override
  void applyPaintTransform(RenderBox child, Matrix4 transform) {
    transform.multiply(_transform);
  }
}
