import 'package:bookkeeper/features/auth/data/auth_repository.dart';
import 'package:bookkeeper/features/category/data/category_repository.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/expense/data/expense_repository.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:bookkeeper/features/income/data/income_repository.dart';
import 'package:bookkeeper/features/statement/data/dto/statement_dto.dart';
import 'package:bookkeeper/features/statement/data/statement_repository.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:mocktail/mocktail.dart';

class MockAuthRepository extends Mock implements AuthRepository {}

class MockExpenseRepository extends Mock implements ExpenseRepository {}

class MockIncomeRepository extends Mock implements IncomeRepository {}

class MockCategoryRepository extends Mock implements CategoryRepository {}

class MockStatementRepository extends Mock implements StatementRepository {}

void registerFallbacks() {
  registerFallbackValue(const YearMonth(2000, 1));
  registerFallbackValue(const CreateExpenseRequest());
  registerFallbackValue(UpdateExpenseRequest());
  registerFallbackValue(const CreateIncomeRequest());
  registerFallbackValue(UpdateIncomeRequest());
  registerFallbackValue(const ImportStatementRequest([]));
}
