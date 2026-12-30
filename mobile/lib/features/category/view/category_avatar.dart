import 'package:flutter/material.dart';

import '../../../core/ui/chart_palette.dart';
import '../data/dto/category_dto.dart';

class CategoryAvatar extends StatelessWidget {
  const CategoryAvatar({super.key, required this.category, required this.categoryIds, this.radius = 20});

  final CategoryResponse? category;
  final Iterable<int> categoryIds;
  final double radius;

  @override
  Widget build(BuildContext context) {
    final color = ChartPalette.forCategory(context, category?.id, categoryIds);
    return CircleAvatar(
      radius: radius,
      backgroundColor: color.withValues(alpha: 0.16),
      child: category == null
          ? Icon(Icons.sell_outlined, size: radius, color: color)
          : Text(
              category!.name.characters.first.toUpperCase(),
              style: TextStyle(fontWeight: FontWeight.w700, color: Theme.of(context).colorScheme.onSurface),
            ),
    );
  }
}
