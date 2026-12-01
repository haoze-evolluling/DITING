part of 'subscription_providers.dart';

const _progressDismissDelay = Duration(milliseconds: 600);
const _progressFadeDelay = Duration(milliseconds: 360);

class SubscriptionUpdateState {
  const SubscriptionUpdateState({
    this.updatingIds = const {},
    this.updatingAll = false,
    this.progress = 0,
    this.currentIndex = 0,
    this.totalCount = 0,
    this.progressVisible = false,
    this.cardProgressId,
    this.cardProgress = 0,
    this.cardProgressVisible = false,
    this.lastMessage,
  });

  final Set<int> updatingIds;
  final bool updatingAll;

  /// 整批更新中的总进度，0~1。
  final double progress;

  /// 当前正在处理的订阅序号（从 1 开始）与批次总数。
  final int currentIndex;
  final int totalCount;

  /// 批量更新进度条是否可见。更新结束后会保持一小段时间，补满再淡出。
  final bool progressVisible;

  /// 单条更新时，卡片内进度条所属的订阅 id 与进度。
  final int? cardProgressId;
  final double cardProgress;
  final bool cardProgressVisible;

  final String? lastMessage;

  bool get isBusy => updatingAll || updatingIds.isNotEmpty;

  SubscriptionUpdateState copyWith({
    Set<int>? updatingIds,
    bool? updatingAll,
    double? progress,
    int? currentIndex,
    int? totalCount,
    bool? progressVisible,
    int? cardProgressId,
    double? cardProgress,
    bool? cardProgressVisible,
    bool clearCardProgress = false,
    String? lastMessage,
    bool clearMessage = false,
  }) => SubscriptionUpdateState(
    updatingIds: updatingIds ?? this.updatingIds,
    updatingAll: updatingAll ?? this.updatingAll,
    progress: progress ?? this.progress,
    currentIndex: currentIndex ?? this.currentIndex,
    totalCount: totalCount ?? this.totalCount,
    progressVisible: progressVisible ?? this.progressVisible,
    cardProgressId: clearCardProgress
        ? null
        : (cardProgressId ?? this.cardProgressId),
    cardProgress: clearCardProgress ? 0 : (cardProgress ?? this.cardProgress),
    cardProgressVisible: clearCardProgress
        ? false
        : (cardProgressVisible ?? this.cardProgressVisible),
    lastMessage: clearMessage ? null : (lastMessage ?? this.lastMessage),
  );
}

/// 批量更新与单条更新共用的进度推进逻辑：下载阶段用真实字节进度，
/// 导入阶段用随时间收敛的曲线补齐，结束后保持可见再交给 UI 淡出。
mixin SubscriptionProgressController on Notifier<SubscriptionUpdateState> {
  Timer? _ticker;
  Timer? _dismissTimer;
  Timer? _cardHideTimer;
  Timer? _cardResetTimer;
  int? _singleId;
  double _itemBase = 0;
  double _itemSpan = 1;
  double _downloadFraction = 0;
  DateTime _itemStartedAt = DateTime.fromMillisecondsSinceEpoch(0);

  void disposeProgress() {
    _ticker?.cancel();
    _dismissTimer?.cancel();
    _cardHideTimer?.cancel();
    _cardResetTimer?.cancel();
  }

  /// 下载器每读到一块正文就回报一次字节进度；总量未知（<= 0）时忽略。
  void reportDownloadProgress(int received, int total) {
    if (total <= 0 || (_singleId == null && !state.updatingAll)) {
      return;
    }
    final fraction = (received / total).clamp(0.0, 1.0).toDouble();
    if (fraction - _downloadFraction < 0.01) {
      return;
    }
    _downloadFraction = fraction;
    _tick();
  }

  void beginBatchProgress(int total) {
    _singleId = null;
    _dismissTimer?.cancel();
    _dismissTimer = null;
    _cardHideTimer?.cancel();
    _cardResetTimer?.cancel();
    state = state.copyWith(
      updatingAll: true,
      progress: 0,
      currentIndex: 0,
      totalCount: total,
      progressVisible: true,
      clearCardProgress: true,
      clearMessage: true,
    );
  }

  void beginBatchItem(int index, int total, int id) {
    _startProgress(index / total, 1 / total);
    state = state.copyWith(
      updatingIds: {id},
      currentIndex: index + 1,
      totalCount: total,
      progress: _itemBase,
    );
  }

  void finishBatchItem(int index, int total) {
    _stopTicker();
    if (!ref.mounted) {
      return;
    }
    state = state.copyWith(
      updatingIds: const {},
      progress: (index + 1) / total,
    );
  }

  /// 整批结束后把进度补满并保持可见，稍后由 UI 淡出。
  void finishBatchProgress(int total, {String? lastMessage}) {
    _stopTicker();
    if (!ref.mounted) {
      return;
    }
    state = state.copyWith(
      updatingAll: false,
      updatingIds: const {},
      progress: 1,
      currentIndex: total,
      totalCount: total,
      lastMessage: lastMessage,
    );
    _dismissTimer?.cancel();
    _dismissTimer = Timer(_progressDismissDelay, () {
      if (!ref.mounted) {
        return;
      }
      state = state.copyWith(progressVisible: false);
    });
  }

  void beginCardProgress(int id) {
    _dismissTimer?.cancel();
    _dismissTimer = null;
    _cardHideTimer?.cancel();
    _cardHideTimer = null;
    _cardResetTimer?.cancel();
    _cardResetTimer = null;
    _singleId = id;
    _startProgress(0, 1);
    state = state.copyWith(
      updatingIds: {id},
      cardProgressId: id,
      cardProgress: 0,
      cardProgressVisible: true,
      progressVisible: false,
      clearMessage: true,
    );
  }

  /// 单条更新结束后把卡片进度补满并保持可见，稍后再淡出并清理。
  void finishCardProgress(int id) {
    _stopTicker();
    _singleId = null;
    if (!ref.mounted) {
      return;
    }
    state = state.copyWith(updatingIds: const {}, cardProgress: 1);
    _cardHideTimer?.cancel();
    _cardHideTimer = Timer(_progressDismissDelay, () {
      if (!ref.mounted) {
        return;
      }
      state = state.copyWith(cardProgressVisible: false);
      _cardResetTimer?.cancel();
      _cardResetTimer = Timer(_progressFadeDelay, () {
        if (!ref.mounted) {
          return;
        }
        state = state.copyWith(clearCardProgress: true);
      });
    });
  }

  void _startProgress(double base, double span) {
    _itemBase = base;
    _itemSpan = span;
    _downloadFraction = 0;
    _itemStartedAt = DateTime.now();
    _ticker?.cancel();
    _ticker = Timer.periodic(const Duration(milliseconds: 200), (_) => _tick());
  }

  void _stopTicker() {
    _ticker?.cancel();
    _ticker = null;
  }

  void _tick() {
    if (!ref.mounted) {
      _stopTicker();
      return;
    }
    final elapsed = DateTime.now().difference(_itemStartedAt).inMilliseconds;
    final simulated = 0.94 * (1 - math.exp(-elapsed / 1800));
    final fraction = math
        .max(simulated, _downloadFraction * 0.7)
        .clamp(0.0, 0.96)
        .toDouble();
    final target = (_itemBase + _itemSpan * fraction)
        .clamp(0.0, 1.0)
        .toDouble();
    final id = _singleId;
    if (id != null) {
      if (target > state.cardProgress + 0.0005) {
        state = state.copyWith(cardProgress: target);
      }
    } else if (target > state.progress + 0.0005) {
      state = state.copyWith(progress: target);
    }
  }
}
