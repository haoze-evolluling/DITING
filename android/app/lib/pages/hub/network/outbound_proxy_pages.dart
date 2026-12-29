import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/apps_bridge.dart';
import 'package:diting_android/data/native/outbound_proxy_bridge.dart';
import 'package:diting_android/pages/forms/form_page.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/state/outbound_proxy_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/app_list_view.dart';
import 'package:diting_android/widgets/installed_apps_list.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

part 'outbound_proxy_apps_page.dart';

const ditingSelfPackage = 'com.haoze.diting';

class OutboundProxyPage extends ConsumerStatefulWidget {
  const OutboundProxyPage({super.key});

  @override
  ConsumerState<OutboundProxyPage> createState() => _OutboundProxyPageState();
}

class _OutboundProxyPageState extends ConsumerState<OutboundProxyPage>
    with WidgetsBindingObserver, PageVisibilityMixin<OutboundProxyPage> {
  final _host = TextEditingController();
  final _port = TextEditingController();
  final _username = TextEditingController();
  final _password = TextEditingController();

  OutboundProxyConfig? _loaded;
  bool _saving = false;
  bool _visible = false;
  bool _foreground = true;

  Timer? _poll;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    final lifecycleState = WidgetsBinding.instance.lifecycleState;
    _foreground =
        lifecycleState == null || lifecycleState == AppLifecycleState.resumed;
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _poll?.cancel();
    _host.dispose();
    _port.dispose();
    _username.dispose();
    _password.dispose();
    super.dispose();
  }

  @override
  void onPageVisibilityChanged(bool visible) {
    _visible = visible;
    _syncPolling(ref.read(outboundProxyConfigProvider).value);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final foreground = state == AppLifecycleState.resumed;
    if (_foreground == foreground) {
      return;
    }
    _foreground = foreground;
    _syncPolling(ref.read(outboundProxyConfigProvider).value);
  }

  void _syncPolling(OutboundProxyConfig? config) {
    final connecting =
        config != null && config.enabled && config.status == 'connecting';
    if (connecting && _visible && _foreground) {
      _poll ??= Timer.periodic(const Duration(seconds: 1), (_) => _tick());
    } else {
      _poll?.cancel();
      _poll = null;
    }
  }

  void _tick() {
    if (!mounted) {
      return;
    }
    final config = ref.read(outboundProxyConfigProvider).value;
    if (!_visible ||
        !_foreground ||
        config == null ||
        !config.enabled ||
        config.status != 'connecting') {
      _syncPolling(config);
      return;
    }
    _bump();
  }

  void _bump() => ref.read(outboundProxyRevisionProvider.notifier).bump();

  Future<void> _persist(OutboundProxyConfig config, {String? status}) async {
    final store = ref.read(outboundProxyStoreProvider);
    await store.write(config);
    if (status != null) {
      await store.setStatus(status, '');
    }
    _bump();
  }

  void _adopt(OutboundProxyConfig config) {
    if (_loaded != null) {
      return;
    }
    _loaded = config;
    _host.text = config.host;
    _port.text = '${config.port}';
    _username.text = config.username;
    _password.text = config.password;
  }

  OutboundProxyConfig _compose(OutboundProxyConfig base) => base.copyWith(
    host: _host.text.trim(),
    port: int.tryParse(_port.text.trim()) ?? 0,
    username: _username.text,
    password: _password.text,
  );

  Future<void> _save(OutboundProxyConfig base) async {
    final l10n = context.l10n;
    final draft = _compose(base);
    final error = draft.enabled
        ? draft.validationError(
            selfPackage: ditingSelfPackage,
            installedPackages: _installedPackages(),
          )
        : null;
    if (error != null) {
      showAppSnack(context, error);
      return;
    }
    setState(() => _saving = true);
    try {
      await _persist(draft, status: draft.enabled ? 'connecting' : 'disabled');
      _loaded = draft;
      if (mounted) showAppSnack(context, l10n.outboundSaved);
    } on Object catch (error) {
      if (mounted) {
        showCaughtAppError(
          context,
          error,
          domain: 'NW',
          source: 'outbound_proxy',
        );
      }
    } finally {
      if (mounted) {
        setState(() => _saving = false);
      }
    }
  }

  Future<void> _reset() async {
    final confirmed = await showFloatingDialog<bool>(
      context: context,
      child: CommonDialog(
        title: context.l10n.outboundResetTitle,
        destructive: true,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: Text(context.l10n.uiCancel),
          ),
          TextButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: Text(context.l10n.uiReset),
          ),
        ],
        child: Text(context.l10n.outboundResetBody),
      ),
    );
    if (confirmed != true || !mounted) {
      return;
    }
    await ref.read(outboundProxyStoreProvider).reset();
    _bump();
    if (!mounted) {
      return;
    }
    setState(() {
      _loaded = null;
      _host.clear();
      _port.clear();
      _username.clear();
      _password.clear();
    });
    showAppSnack(context, context.l10n.outboundResetDone);
  }

  Set<String>? _installedPackages() {
    final snapshot = ref.read(installedAppsProvider).value;
    return snapshot == null || snapshot.error != null
        ? null
        : snapshot.packageNames;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final asyncConfig = ref.watch(outboundProxyConfigProvider);
    final config = asyncConfig.value;
    _syncPolling(config);
    if (config == null) {
      return CommonScaffold(
        title: l10n.hubOutboundProxy,
        body: const Center(child: CommonCircleLoading.page()),
      );
    }
    _adopt(config);
    final apps = ref.watch(installedAppsProvider).value;
    final appLabel = _labelOf(
      l10n,
      config.proxyAppPackage,
      apps?.apps ?? const [],
    );
    final validation = config.enabled
        ? _compose(config).validationError(
            selfPackage: ditingSelfPackage,
            installedPackages: _installedPackages(),
          )
        : null;
    final perApp = config.scope == OutboundProxyScope.apps;
    final targetCount = config.effectiveTargets.length;
    return CommonScaffold(
      title: l10n.hubOutboundProxy,
      menuItems: [
        CommonPopupMenuItem(
          label: l10n.outboundResetMenu,
          glyph: TablerIcons.restore,
          danger: true,
          onPressed: _saving ? null : _reset,
        ),
      ],
      body: PageBody(
        children: [
          generateSection(
            title: l10n.outboundSectionProxy,
            items: [
              ListItem.toggle(
                leading: const Icon(TablerIcons.route),
                title: Text(l10n.outboundEnable),
                subtitle: Text(
                  _statusLabel(l10n, config),
                  style: AppTextRole.supportingText
                      .of(context)
                      .copyWith(color: _statusColor(context, config)),
                ),
                value: config.enabled,
                onChanged: _saving
                    ? null
                    : (value) => _persist(
                        config.copyWith(enabled: value),
                        status: value ? 'connecting' : 'disabled',
                      ),
              ),
              ListItem(
                leading: const Icon(TablerIcons.apps),
                title: Text(l10n.outboundApp),
                subtitle: Text(
                  config.proxyAppPackage.isEmpty
                      ? l10n.outboundNoApp
                      : appLabel,
                ),
                onTap: () => context.push(HubPaths.outboundProxyApps),
              ),
              ListItem<OutboundProxyScope>.options(
                leading: const Icon(TablerIcons.filter),
                title: Text(l10n.outboundScopeTitle),
                value: config.scope,
                options: OutboundProxyScope.values,
                textBuilder: (scope) => scope == OutboundProxyScope.apps
                    ? l10n.outboundScopeApps
                    : l10n.outboundScopeAll,
                onChanged: _saving
                    ? (_) {}
                    : (value) => _persist(config.copyWith(scope: value)),
              ),
              if (perApp)
                ListItem(
                  leading: const Icon(TablerIcons.list_details),
                  title: Text(l10n.outboundTargets),
                  subtitle: Text(
                    targetCount == 0
                        ? l10n.appSelectionNoAppsYet
                        : l10n.appSelectionCount('$targetCount'),
                  ),
                  onTap: () => context.push(HubPaths.outboundProxyTargets),
                ),
            ],
            footer: _statusNote(context, config),
          ),
          generateSection(
            title: l10n.outboundProxyServerSection,
            items: [
              ListItem<OutboundProxyProtocol>.options(
                title: Text(l10n.obsProtocol),
                value: config.protocol,
                options: OutboundProxyProtocol.values,
                textBuilder: (protocol) => protocol.label,
                onChanged: _saving
                    ? (_) {}
                    : (value) => _persist(config.copyWith(protocol: value)),
              ),
              FormRowTextField(
                title: l10n.outboundHostLabel,
                titleTrailing: _hostHint(context, l10n),
                controller: _host,
                hintText: '127.0.0.1',
                keyboardType: TextInputType.url,
                textInputAction: TextInputAction.next,
                machineText: true,
                onChanged: _handleFieldChanged,
              ),
              FormRowTextField(
                title: l10n.commonPort,
                controller: _port,
                hintText: '7890',
                keyboardType: TextInputType.number,
                textInputAction: TextInputAction.next,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(5),
                ],
                machineText: true,
                onChanged: _handleFieldChanged,
              ),
              FormRowTextField(
                title: l10n.outboundUsernameLabel,
                controller: _username,
                textInputAction: TextInputAction.next,
                machineText: true,
                onChanged: _handleFieldChanged,
              ),
              FormRowSecretTextField(
                title: l10n.outboundPasswordLabel,
                controller: _password,
                textInputAction: TextInputAction.done,
                onChanged: _handleFieldChanged,
                onFieldSubmitted: (_) => _save(config),
              ),
            ],
          ),
          if (validation != null)
            SectionNote(
              text: validation,
              tone: SectionNoteTone.error,
              glyph: TablerIcons.alert_circle,
            ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
            child: TonalButton(
              label: l10n.commonSave,
              size: TonalButtonSize.section,
              onPressed: _saving ? null : () => _save(config),
            ),
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  void _handleFieldChanged(String _) => setState(() {});

  Widget _hostHint(BuildContext context, AppL10n l10n) {
    return CommonMinIconButtonTheme(
      child: IconButton(
        tooltip: l10n.outboundHostHelper,
        onPressed: () => showAppSnack(context, l10n.outboundHostHelper),
        icon: Icon(
          TablerIcons.alert_circle,
          size: 16,
          color: context.colorScheme.onSurfaceVariant,
        ),
      ),
    );
  }

  static String _statusLabel(AppL10n l10n, OutboundProxyConfig config) {
    if (!config.enabled) {
      return l10n.outboundStatusOff;
    }
    return switch (config.status) {
      'connecting' => l10n.outboundStatusConnecting,
      'ready' => l10n.outboundStatusReady,
      'error' =>
        config.statusMessage.isEmpty
            ? l10n.outboundStatusFailed
            : config.statusMessage,
      _ => l10n.outboundStatusOff,
    };
  }

  static Color _statusColor(BuildContext context, OutboundProxyConfig config) {
    final colorScheme = context.colorScheme;
    if (!config.enabled) {
      return colorScheme.onSurfaceVariant;
    }
    return switch (config.status) {
      'ready' => colorScheme.success,
      'error' => colorScheme.error,
      'connecting' => colorScheme.primary,
      _ => colorScheme.onSurfaceVariant,
    };
  }

  static SectionNote? _statusNote(
    BuildContext context,
    OutboundProxyConfig config,
  ) {
    if (!config.enabled) {
      return null;
    }
    final l10n = context.l10n;
    return switch (config.status) {
      'error' => SectionNote(
        text: l10n.outboundFooterError,
        tone: SectionNoteTone.error,
        glyph: TablerIcons.alert_circle,
      ),
      'ready' => SectionNote(
        text: l10n.outboundFooterReady,
        tone: SectionNoteTone.success,
        glyph: TablerIcons.circle_check,
      ),
      'connecting' => SectionNote(
        text: l10n.outboundFooterConnecting,
        tone: SectionNoteTone.info,
        glyph: TablerIcons.clock,
      ),
      _ => null,
    };
  }

  static String _labelOf(
    AppL10n l10n,
    String packageName,
    List<InstalledApp> apps,
  ) {
    if (packageName.isEmpty) {
      return l10n.outboundNoApp;
    }
    for (final app in apps) {
      if (app.packageName == packageName) {
        return app.label;
      }
    }
    return packageName;
  }
}
