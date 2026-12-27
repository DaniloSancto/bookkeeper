import 'dart:async';

import 'package:flutter/material.dart';

import 'app_log.dart';
import 'debug_log_page.dart';

/// Opens [DebugLogPage] over whatever screen is showing when the device is shaken.
class DebugLogLauncher extends StatefulWidget {
  const DebugLogLauncher(
      {super.key, required this.log, required this.shakes, required this.navigatorKey, required this.child});

  final AppLog log;
  final Stream<void> shakes;
  final GlobalKey<NavigatorState> navigatorKey;
  final Widget child;

  @override
  State<DebugLogLauncher> createState() => _DebugLogLauncherState();
}

class _DebugLogLauncherState extends State<DebugLogLauncher> {
  late final StreamSubscription<void> _subscription;
  bool _open = false;

  @override
  void initState() {
    super.initState();
    _subscription = widget.shakes.listen(
      (_) => _show(),
      // No accelerometer: the panel is just unreachable.
      onError: (Object e) => debugPrint('Shake detection unavailable: $e'),
    );
  }

  @override
  void dispose() {
    _subscription.cancel();
    super.dispose();
  }

  Future<void> _show() async {
    final navigator = widget.navigatorKey.currentState;
    if (_open || navigator == null) return;
    _open = true;
    await navigator.push(MaterialPageRoute<void>(fullscreenDialog: true, builder: (_) => DebugLogPage(log: widget.log)));
    _open = false;
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
