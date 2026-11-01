import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../cubit/auth_cubit.dart';

class AccountMenuButton extends StatelessWidget {
  const AccountMenuButton({super.key});

  @override
  Widget build(BuildContext context) {
    final user = context.select((AuthCubit cubit) => cubit.state.user);
    return PopupMenuButton<void>(
      tooltip: 'Conta',
      icon: const Icon(Icons.account_circle_outlined),
      itemBuilder: (context) => [
        if (user != null)
          PopupMenuItem(
            enabled: false,
            child: ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(user.name),
              subtitle: Text(user.email),
            ),
          ),
        PopupMenuItem(
          onTap: () => context.read<AuthCubit>().logout(),
          child: const ListTile(contentPadding: EdgeInsets.zero, leading: Icon(Icons.logout), title: Text('Sair')),
        ),
      ],
    );
  }
}
