import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';

import '../../../core/contract/contract.dart';
import 'statement_import_page.dart';

/// Picks a bank statement or card bill PDF and opens its review.
class ImportStatementButton extends StatelessWidget {
  const ImportStatementButton({super.key, required this.onImported});

  /// Records were created; the screen behind should reload.
  final VoidCallback onImported;

  Future<void> _import(BuildContext context) async {
    final file = await FilePicker.pickFile(type: FileType.custom, allowedExtensions: const ['pdf']);
    if (file == null || !context.mounted) return;
    final bytes = await file.readAsBytes();
    if (!context.mounted) return;
    final result = await Navigator.push(
        context, StatementImportPage.route(UploadFile(bytes: bytes, filename: file.name)));
    if (result == null || !context.mounted) return;
    onImported();
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(importSummary(result))));
  }

  @override
  Widget build(BuildContext context) => IconButton(
        tooltip: 'Importar extrato ou fatura',
        icon: const Icon(Icons.upload_file_outlined),
        onPressed: () => _import(context),
      );
}
