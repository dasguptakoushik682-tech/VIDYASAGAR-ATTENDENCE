import 'package:flutter/material.dart';
import '../../models/models.dart';
import '../widgets/common_widgets.dart';

class AdminRoleManagementTab extends StatefulWidget {
  final String currentAdminId;
  final List<AdminUser> admins;
  final List<TeacherUser> teachers;
  final List<StudentProfile> students;
  final bool isBusy;
  final void Function(String fullName, String email) onAddAdmin;
  final ValueChanged<AdminUser> onRemoveAdmin;
  final void Function(AdminUser admin, Gender gender, String? subject)
      onDemoteAdminToTeacher;
  final ValueChanged<TeacherUser> onPromoteTeacherToAdmin;
  final ValueChanged<TeacherUser> onRemoveTeacher;
  final void Function(StudentProfile student, String? email, String? subject)
      onPromoteStudentToTeacher;

  const AdminRoleManagementTab({
    super.key,
    required this.currentAdminId,
    required this.admins,
    required this.teachers,
    required this.students,
    required this.isBusy,
    required this.onAddAdmin,
    required this.onRemoveAdmin,
    required this.onDemoteAdminToTeacher,
    required this.onPromoteTeacherToAdmin,
    required this.onRemoveTeacher,
    required this.onPromoteStudentToTeacher,
  });

  @override
  State<AdminRoleManagementTab> createState() => _AdminRoleManagementTabState();
}

class _AdminRoleManagementTabState extends State<AdminRoleManagementTab> {
  int _selectedSection = 0; // 0 = Admins, 1 = Teachers, 2 = Students
  String _searchQuery = '';

  Future<void> _showAddAdminDialog() async {
    final nameController = TextEditingController();
    final emailController = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) {
          final isValid = nameController.text.trim().length >= 2 &&
              emailController.text.trim().contains('@');
          return AlertDialog(
            title: const Text('Add New Admin'),
            content: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(
                  key: const Key('add_admin_name_input'),
                  controller: nameController,
                  onChanged: (_) => setDialogState(() {}),
                  decoration: const InputDecoration(
                    labelText: 'Full Name',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 10),
                TextField(
                  key: const Key('add_admin_email_input'),
                  controller: emailController,
                  onChanged: (_) => setDialogState(() {}),
                  keyboardType: TextInputType.emailAddress,
                  decoration: const InputDecoration(
                    labelText: 'Google Email',
                    border: OutlineInputBorder(),
                  ),
                ),
              ],
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(ctx).pop(),
                child: const Text('Cancel'),
              ),
              FilledButton(
                key: const Key('confirm_add_admin_button'),
                onPressed: isValid
                    ? () {
                        final name = nameController.text.trim();
                        final email = emailController.text.trim();
                        Navigator.of(ctx).pop();
                        widget.onAddAdmin(name, email);
                      }
                    : null,
                child: const Text('Add Admin'),
              ),
            ],
          );
        },
      ),
    );
  }

  Future<void> _confirmRemoveAdmin(AdminUser target) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Remove Admin?'),
        content:
            Text('Revoke Admin privileges for ${target.fullName} (${target.email})?'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_remove_admin_button'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Remove Admin'),
          ),
        ],
      ),
    );
    if (ok == true) widget.onRemoveAdmin(target);
  }

  Future<void> _showDemoteAdminDialog(AdminUser target) async {
    var gender = Gender.male;
    final subjectController = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          title: const Text('Change Role to Teacher'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Demote ${target.fullName} (${target.email}) from Admin to Teacher?',
                style: Theme.of(ctx).textTheme.bodySmall,
              ),
              const SizedBox(height: 10),
              Wrap(
                spacing: 8,
                children: Gender.values.map((g) {
                  return ChoiceChip(
                    label: Text(g.label),
                    selected: gender == g,
                    onSelected: (_) => setDialogState(() => gender = g),
                  );
                }).toList(),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: subjectController,
                decoration: const InputDecoration(
                  labelText: 'Subject (Optional)',
                  border: OutlineInputBorder(),
                ),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(),
              child: const Text('Cancel'),
            ),
            FilledButton(
              key: const Key('confirm_demote_admin_button'),
              onPressed: () {
                final subj = subjectController.text.trim();
                Navigator.of(ctx).pop();
                widget.onDemoteAdminToTeacher(
                  target,
                  gender,
                  subj.isEmpty ? null : subj,
                );
              },
              child: const Text('Demote to Teacher'),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _confirmPromoteTeacher(TeacherUser teacher) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Promote Teacher to Admin?'),
        content: Text(
            '${teacher.fullName} (${teacher.email}) will gain full Admin access.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_promote_teacher_button'),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Promote to Admin'),
          ),
        ],
      ),
    );
    if (ok == true) widget.onPromoteTeacherToAdmin(teacher);
  }

  Future<void> _confirmRemoveTeacher(TeacherUser teacher) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Remove Teacher?'),
        content: Text('Remove ${teacher.fullName} (${teacher.email}) from faculty?'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_remove_teacher_button'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Remove Teacher'),
          ),
        ],
      ),
    );
    if (ok == true) widget.onRemoveTeacher(teacher);
  }

  Future<void> _showPromoteStudentDialog(StudentProfile stu) async {
    final emailController = TextEditingController(text: stu.email ?? '');
    final subjectController = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Promote Student to Teacher'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Promote ${stu.fullName} (${stu.className} Sec ${stu.section}) to Teacher?',
              style: Theme.of(ctx).textTheme.bodySmall,
            ),
            const SizedBox(height: 10),
            TextField(
              controller: emailController,
              keyboardType: TextInputType.emailAddress,
              decoration: const InputDecoration(
                labelText: 'Teacher Email',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: subjectController,
              decoration: const InputDecoration(
                labelText: 'Subject (Optional)',
                border: OutlineInputBorder(),
              ),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_promote_student_button'),
            onPressed: () {
              final em = emailController.text.trim();
              final subj = subjectController.text.trim();
              Navigator.of(ctx).pop();
              widget.onPromoteStudentToTeacher(
                stu,
                em.isEmpty ? null : em,
                subj.isEmpty ? null : subj,
              );
            },
            child: const Text('Promote to Teacher'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final q = _searchQuery.trim().toLowerCase();

    final filteredAdmins = q.isEmpty
        ? widget.admins
        : widget.admins
            .where((a) =>
                a.fullName.toLowerCase().contains(q) ||
                a.email.toLowerCase().contains(q))
            .toList();
    final filteredTeachers = q.isEmpty
        ? widget.teachers
        : widget.teachers
            .where((t) =>
                t.fullName.toLowerCase().contains(q) ||
                t.email.toLowerCase().contains(q))
            .toList();
    final filteredStudents = q.isEmpty
        ? widget.students
        : widget.students
            .where((s) =>
                s.fullName.toLowerCase().contains(q) ||
                (s.email?.toLowerCase().contains(q) ?? false) ||
                s.className.toLowerCase().contains(q) ||
                s.rollNumber.toLowerCase().contains(q))
            .toList();

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Role Management',
                    style: Theme.of(context)
                        .textTheme
                        .titleLarge
                        ?.copyWith(fontWeight: FontWeight.bold),
                  ),
                  Text(
                    'Only Admins can manage roles, promotions, and access.',
                    style: Theme.of(context)
                        .textTheme
                        .bodySmall
                        ?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            FilledButton.icon(
              key: const Key('add_admin_button'),
              onPressed: widget.isBusy ? null : _showAddAdminDialog,
              style: FilledButton.styleFrom(minimumSize: const Size(0, 48)),
              icon: const Icon(Icons.person_add, size: 18),
              label: const Text('Add Admin'),
            ),
          ],
        ),
        const SizedBox(height: 12),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              ChoiceChip(
                key: const Key('roles_filter_admins'),
                label: Text('Admins (${widget.admins.length})'),
                selected: _selectedSection == 0,
                onSelected: (_) => setState(() => _selectedSection = 0),
              ),
              const SizedBox(width: 8),
              ChoiceChip(
                key: const Key('roles_filter_teachers'),
                label: Text('Teachers (${widget.teachers.length})'),
                selected: _selectedSection == 1,
                onSelected: (_) => setState(() => _selectedSection = 1),
              ),
              const SizedBox(width: 8),
              ChoiceChip(
                key: const Key('roles_filter_students'),
                label: Text('Students (${widget.students.length})'),
                selected: _selectedSection == 2,
                onSelected: (_) => setState(() => _selectedSection = 2),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const Key('roles_search_input'),
          onChanged: (v) => setState(() => _searchQuery = v),
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.search),
            labelText: 'Search by name, email, or class',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 12),
        if (_selectedSection == 0) ...[
          if (filteredAdmins.isEmpty)
            const _EmptyRoleMessage('No matching admins found.')
          else
            ...filteredAdmins.map((item) {
              final isSelf = item.id == widget.currentAdminId;
              return Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      children: [
                        Row(
                          children: [
                            AvatarView(
                              photoUrl: item.photoUrl,
                              gender: Gender.male,
                              name: item.fullName,
                              size: 46,
                            ),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    isSelf
                                        ? '${item.fullName} (You)'
                                        : item.fullName,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleSmall
                                        ?.copyWith(fontWeight: FontWeight.bold),
                                  ),
                                  Text(
                                    item.email,
                                    style: Theme.of(context)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(
                                            color: scheme.onSurfaceVariant),
                                  ),
                                ],
                              ),
                            ),
                            Icon(Icons.admin_panel_settings,
                                color: scheme.primary),
                          ],
                        ),
                        if (!isSelf) ...[
                          const SizedBox(height: 10),
                          Row(
                            children: [
                              Expanded(
                                child: OutlinedButton.icon(
                                  key: Key('demote_admin_${item.id}'),
                                  style: OutlinedButton.styleFrom(
                                      minimumSize: const Size.fromHeight(48)),
                                  onPressed: widget.isBusy
                                      ? null
                                      : () => _showDemoteAdminDialog(item),
                                  icon: const Icon(Icons.arrow_downward,
                                      size: 16),
                                  label: const Text('Change Role'),
                                ),
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: OutlinedButton.icon(
                                  key: Key('remove_admin_${item.id}'),
                                  style: OutlinedButton.styleFrom(
                                    minimumSize: const Size.fromHeight(48),
                                    foregroundColor: scheme.error,
                                  ),
                                  onPressed: widget.isBusy
                                      ? null
                                      : () => _confirmRemoveAdmin(item),
                                  icon: const Icon(Icons.delete, size: 16),
                                  label: const Text('Remove Admin'),
                                ),
                              ),
                            ],
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              );
            }),
        ] else if (_selectedSection == 1) ...[
          if (filteredTeachers.isEmpty)
            const _EmptyRoleMessage('No matching teachers found.')
          else
            ...filteredTeachers.map((t) {
              return Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      children: [
                        Row(
                          children: [
                            AvatarView(
                              photoUrl: t.photoUrl,
                              gender: t.genderEnum,
                              name: t.fullName,
                              size: 46,
                            ),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    t.fullName,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleSmall
                                        ?.copyWith(fontWeight: FontWeight.bold),
                                  ),
                                  Text(
                                    t.email,
                                    style: Theme.of(context)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(
                                            color: scheme.onSurfaceVariant),
                                  ),
                                  if (t.subject != null &&
                                      t.subject!.trim().isNotEmpty)
                                    Text(
                                      'Subject: ${t.subject}',
                                      style: Theme.of(context)
                                          .textTheme
                                          .labelSmall
                                          ?.copyWith(color: scheme.primary),
                                    ),
                                ],
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 10),
                        Row(
                          children: [
                            Expanded(
                              child: FilledButton.icon(
                                key: Key('promote_teacher_${t.id}'),
                                style: FilledButton.styleFrom(
                                    minimumSize: const Size.fromHeight(48)),
                                onPressed: widget.isBusy
                                    ? null
                                    : () => _confirmPromoteTeacher(t),
                                icon:
                                    const Icon(Icons.arrow_upward, size: 16),
                                label: const Text('Promote To Admin'),
                              ),
                            ),
                            IconButton(
                              key: Key('remove_teacher_${t.id}'),
                              tooltip: 'Remove ${t.fullName}',
                              onPressed: widget.isBusy
                                  ? null
                                  : () => _confirmRemoveTeacher(t),
                              icon: Icon(Icons.delete, color: scheme.error),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              );
            }),
        ] else ...[
          if (filteredStudents.isEmpty)
            const _EmptyRoleMessage('No matching students found.')
          else
            ...filteredStudents.map((stu) {
              return Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      children: [
                        Row(
                          children: [
                            AvatarView(
                              photoUrl: stu.photoUrl,
                              gender: stu.genderEnum,
                              name: stu.fullName,
                              size: 46,
                            ),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    stu.fullName,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleSmall
                                        ?.copyWith(fontWeight: FontWeight.bold),
                                  ),
                                  Text(
                                    stu.email != null &&
                                            stu.email!.trim().isNotEmpty
                                        ? stu.email!
                                        : 'Roll ${stu.rollNumber}',
                                    style: Theme.of(context)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(
                                            color: scheme.onSurfaceVariant),
                                  ),
                                  Text(
                                    '${stu.className} • Section ${stu.section}',
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelSmall
                                        ?.copyWith(color: scheme.primary),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 10),
                        OutlinedButton.icon(
                          key: Key('promote_student_${stu.id}'),
                          style: OutlinedButton.styleFrom(
                              minimumSize: const Size.fromHeight(48)),
                          onPressed: widget.isBusy
                              ? null
                              : () => _showPromoteStudentDialog(stu),
                          icon: const Icon(Icons.arrow_upward, size: 16),
                          label: const Text('Promote To Teacher'),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            }),
        ],
      ],
    );
  }
}

class _EmptyRoleMessage extends StatelessWidget {
  final String message;

  const _EmptyRoleMessage(this.message);

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Text(message, style: Theme.of(context).textTheme.bodyMedium),
    );
  }
}
