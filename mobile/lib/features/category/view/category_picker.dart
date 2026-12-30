import 'package:flutter/material.dart';

import '../../../core/ui/chart_palette.dart';
import '../data/dto/category_dto.dart';

/// One chip per category, plus one to create a new category on the spot.
class CategoryPicker extends StatelessWidget {
  const CategoryPicker({
    super.key,
    required this.categories,
    required this.selectedId,
    required this.onChanged,
    required this.onCreate,
  });

  final List<CategoryResponse> categories;
  final int? selectedId;

  /// Null when the selected category is tapped again.
  final ValueChanged<int?> onChanged;
  final Future<void> Function(String name) onCreate;

  Future<void> _create(BuildContext context) async {
    final controller = TextEditingController();
    final name = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Nova categoria'),
        content: TextField(
          controller: controller,
          autofocus: true,
          textCapitalization: TextCapitalization.sentences,
          decoration: const InputDecoration(hintText: 'Ex.: Mercado, Salário'),
          onSubmitted: (value) => Navigator.pop(context, value),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(context, controller.text), child: const Text('Criar')),
        ],
      ),
    );
    controller.dispose();
    if (name != null) await onCreate(name);
  }

  @override
  Widget build(BuildContext context) {
    final ids = categories.map((c) => c.id);
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        for (final category in categories)
          ChoiceChip(
            avatar: CircleAvatar(radius: 5, backgroundColor: ChartPalette.forCategory(context, category.id, ids)),
            label: Text(category.name),
            selected: selectedId == category.id,
            onSelected: (selected) => onChanged(selected ? category.id : null),
          ),
        ActionChip(
          avatar: const Icon(Icons.add, size: 18),
          label: const Text('Nova'),
          onPressed: () => _create(context),
        ),
      ],
    );
  }
}
