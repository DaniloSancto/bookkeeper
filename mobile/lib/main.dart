import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';

import 'app/app.dart';
import 'app/app_config.dart';
import 'core/debug/debug_log_launcher.dart';
import 'core/debug/debug_logging.dart';
import 'core/network/api_client.dart';
import 'core/network/token_storage.dart';
import 'features/auth/data/auth_repository.dart';
import 'features/category/data/category_repository.dart';
import 'features/expense/data/expense_repository.dart';
import 'features/income/data/income_repository.dart';
import 'features/loan/data/loan_repository.dart';
import 'features/statement/data/statement_repository.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  Intl.defaultLocale = 'pt_BR';
  await initializeDateFormatting('pt_BR');

  // Debug builds only: kDebugMode is a constant, so release drops all of it.
  final log = kDebugMode ? await DebugLogging.install() : null;

  final tokens = SecureTokenStorage();
  final client = ApiClient(baseUrl: AppConfig.apiBaseUrl, tokens: tokens, onCall: log?.recordCall);
  final navigatorKey = GlobalKey<NavigatorState>();

  final app = BookkeeperApp(
    navigatorKey: navigatorKey,
    auth: ApiAuthRepository(client, tokens),
    expenses: ApiExpenseRepository(client),
    incomes: ApiIncomeRepository(client),
    categories: ApiCategoryRepository(client),
    loans: ApiLoanRepository(client),
    statements: ApiStatementRepository(client),
  );
  runApp(log == null
      ? app
      : DebugLogLauncher(log: log, shakes: DebugLogging.shakes(), navigatorKey: navigatorKey, child: app));
}
