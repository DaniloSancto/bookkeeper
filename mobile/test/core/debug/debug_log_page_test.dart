import 'dart:async';

import 'package:bookkeeper/core/debug/app_log.dart';
import 'package:bookkeeper/core/debug/debug_log_launcher.dart';
import 'package:bookkeeper/core/debug/debug_log_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';

void main() {
  late AppLog log;

  setUpAll(() => initializeDateFormatting('pt_BR'));

  setUp(() {
    log = AppLog()
      ..add(LogLevel.info, LogSource.api, 'POST /expenses → 201')
      ..add(LogLevel.error, LogSource.api, 'GET /loans → 500', details: 'java.lang.NullPointerException')
      ..add(LogLevel.error, LogSource.app, 'Bad state: boom');
  });

  testWidgets('lists the entries, expands details and filters', (tester) async {
    await tester.pumpWidget(MaterialApp(home: DebugLogPage(log: log)));
    expect(find.text('Hoje'), findsOneWidget);
    expect(find.text('POST /expenses → 201'), findsOneWidget);
    expect(find.text('Bad state: boom'), findsOneWidget);

    await tester.tap(find.text('GET /loans → 500'));
    await tester.pumpAndSettle();
    expect(find.textContaining('NullPointerException'), findsOneWidget);

    await tester.tap(find.widgetWithText(ChoiceChip, 'API'));
    await tester.pumpAndSettle();
    expect(find.text('Bad state: boom'), findsNothing);

    await tester.tap(find.widgetWithText(ChoiceChip, 'Erros'));
    await tester.pumpAndSettle();
    expect(find.text('POST /expenses → 201'), findsNothing);
    expect(find.text('Bad state: boom'), findsOneWidget);
  });

  testWidgets('shows new entries live and clears after confirmation', (tester) async {
    await tester.pumpWidget(MaterialApp(home: DebugLogPage(log: log)));
    log.add(LogLevel.warning, LogSource.app, 'novo');
    await tester.pump();
    expect(find.text('novo'), findsOneWidget);

    await tester.tap(find.byTooltip('Limpar logs'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Limpar'));
    await tester.pumpAndSettle();
    expect(find.text('Nenhum log'), findsOneWidget);
  });

  testWidgets('a shake opens the panel, once, and again after closing it', (tester) async {
    final shakes = StreamController<void>();
    addTearDown(shakes.close);
    final navigator = GlobalKey<NavigatorState>();
    await tester.pumpWidget(DebugLogLauncher(
      log: log,
      shakes: shakes.stream,
      navigatorKey: navigator,
      child: MaterialApp(navigatorKey: navigator, home: const Text('home')),
    ));

    shakes..add(null)..add(null);
    await tester.pumpAndSettle();
    expect(find.byType(DebugLogPage), findsOneWidget);

    navigator.currentState!.pop();
    await tester.pumpAndSettle();
    expect(find.byType(DebugLogPage), findsNothing);

    shakes.add(null);
    await tester.pumpAndSettle();
    expect(find.byType(DebugLogPage), findsOneWidget);
  });
}
