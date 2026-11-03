import 'package:flutter/material.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';

import 'app/app.dart';
import 'app/app_config.dart';
import 'core/network/api_client.dart';
import 'core/network/token_storage.dart';
import 'features/auth/data/auth_repository.dart';
import 'features/category/data/category_repository.dart';
import 'features/expense/data/expense_repository.dart';
import 'features/income/data/income_repository.dart';
import 'features/statement/data/statement_repository.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  Intl.defaultLocale = 'pt_BR';
  await initializeDateFormatting('pt_BR');

  final tokens = SecureTokenStorage();
  final client = ApiClient(baseUrl: AppConfig.apiBaseUrl, tokens: tokens);

  runApp(BookkeeperApp(
    auth: ApiAuthRepository(client, tokens),
    expenses: ApiExpenseRepository(client),
    incomes: ApiIncomeRepository(client),
    categories: ApiCategoryRepository(client),
    statements: ApiStatementRepository(client),
  ));
}
