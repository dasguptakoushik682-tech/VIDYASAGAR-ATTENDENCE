import 'package:flutter/material.dart';
import '../../models/models.dart';

Future<void> showOverrideAttendanceDialog({
  required BuildContext context,
  required StudentProfile student,
  required void Function(AttendanceStatus status, String? notes) onConfirm,
}) {
  var status = AttendanceStatus.present;
  final notesController = TextEditingController();

  return showDialog<void>(
    context: context,
    builder: (ctx) {
      return StatefulBuilder(
        builder: (ctx, setState) {
          return AlertDialog(
            title: Text('Manual Override • ${student.fullName}'),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    "Correct today's attendance or mark Present if the student forgot their phone.",
                    style: Theme.of(ctx).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 12),
                  Wrap(
                    spacing: 8,
                    children: AttendanceStatus.values.map((st) {
                      return ChoiceChip(
                        key: Key('override_status_${st.name}'),
                        label: Text(st.label),
                        selected: status == st,
                        onSelected: (_) => setState(() => status = st),
                      );
                    }).toList(),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    key: const Key('override_notes_input'),
                    controller: notesController,
                    decoration: const InputDecoration(
                      labelText: 'Reason / Note (Optional)',
                      border: OutlineInputBorder(),
                    ),
                    maxLines: 1,
                  ),
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(ctx).pop(),
                child: const Text('Cancel'),
              ),
              FilledButton(
                key: const Key('override_confirm_button'),
                onPressed: () {
                  final rawNotes = notesController.text.trim();
                  Navigator.of(ctx).pop();
                  onConfirm(status, rawNotes.isEmpty ? null : rawNotes);
                },
                child: const Text('Save Override'),
              ),
            ],
          );
        },
      );
    },
  );
}

Future<void> showClassEditorDialog({
  required BuildContext context,
  SchoolClass? initialClass,
  required List<TeacherUser> teachers,
  required void Function(
    String name,
    int level,
    String section,
    List<String> assignedTeacherIds,
  ) onSave,
}) {
  var level = initialClass?.level ?? 9;
  final sectionController =
      TextEditingController(text: initialClass?.section ?? 'A');
  final nameController =
      TextEditingController(text: initialClass?.name ?? 'Class 9');
  final selectedTeachers = <String>{
    ...?initialClass?.assignedTeacherIds,
  };

  return showDialog<void>(
    context: context,
    builder: (ctx) {
      return StatefulBuilder(
        builder: (ctx, setState) {
          final isValid = nameController.text.trim().length >= 2 &&
              sectionController.text.trim().isNotEmpty;
          final isOtpTier = AttendanceMode.fromLevel(level) == AttendanceMode.otp;

          return AlertDialog(
            title: Text(
              initialClass == null
                  ? 'Create Class'
                  : 'Edit ${initialClass.displayTitle}',
            ),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  TextField(
                    key: const Key('class_name_input'),
                    controller: nameController,
                    onChanged: (_) => setState(() {}),
                    decoration: const InputDecoration(
                      labelText: 'Class Name',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Grade Level (1–12)',
                    style: Theme.of(ctx).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: List.generate(12, (idx) => idx + 1).map((lvl) {
                      return ChoiceChip(
                        label: Text('$lvl'),
                        selected: level == lvl,
                        onSelected: (_) => setState(() {
                          level = lvl;
                          if (initialClass == null) {
                            nameController.text = 'Class $lvl';
                          }
                        }),
                      );
                    }).toList(),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    isOtpTier
                        ? 'Senior Tier (9–12): Daily OTP Attendance'
                        : 'Junior Tier (1–8): Manual Attendance',
                    style: Theme.of(ctx).textTheme.bodySmall?.copyWith(
                          color: Theme.of(ctx).colorScheme.primary,
                        ),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    key: const Key('class_section_input'),
                    controller: sectionController,
                    onChanged: (val) {
                      final normalized = val.toUpperCase();
                      final trimmed = normalized.length > 4
                          ? normalized.substring(0, 4)
                          : normalized;
                      if (trimmed != val) {
                        sectionController.value = TextEditingValue(
                          text: trimmed,
                          selection:
                              TextSelection.collapsed(offset: trimmed.length),
                        );
                      }
                      setState(() {});
                    },
                    decoration: const InputDecoration(
                      labelText: 'Section (e.g. A, B)',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  if (teachers.isNotEmpty) ...[
                    const SizedBox(height: 12),
                    Text(
                      'Assign Teachers',
                      style: Theme.of(ctx).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: teachers.map((t) {
                        final selected = selectedTeachers.contains(t.id);
                        return FilterChip(
                          label: Text(t.fullName),
                          selected: selected,
                          onSelected: (checked) => setState(() {
                            if (checked) {
                              selectedTeachers.add(t.id);
                            } else {
                              selectedTeachers.remove(t.id);
                            }
                          }),
                        );
                      }).toList(),
                    ),
                  ],
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(ctx).pop(),
                child: const Text('Cancel'),
              ),
              FilledButton(
                key: const Key('save_class_button'),
                onPressed: isValid
                    ? () {
                        final name = nameController.text.trim();
                        final section = sectionController.text.trim();
                        Navigator.of(ctx).pop();
                        onSave(name, level, section, selectedTeachers.toList());
                      }
                    : null,
                child: const Text('Save'),
              ),
            ],
          );
        },
      );
    },
  );
}

Future<void> showStudentEditorDialog({
  required BuildContext context,
  StudentProfile? initialStudent,
  required List<SchoolClass> classes,
  SchoolClass? defaultClass,
  bool juniorOnly = false,
  required void Function(
    String fullName,
    String rollNumber,
    SchoolClass schoolClass,
    Gender gender,
  ) onSave,
}) {
  final selectableClasses = juniorOnly
      ? classes.where((c) => c.level <= 8).toList()
      : classes;

  final nameController =
      TextEditingController(text: initialStudent?.fullName ?? '');
  final rollController =
      TextEditingController(text: initialStudent?.rollNumber ?? '');
  var gender = initialStudent?.genderEnum ?? Gender.male;

  SchoolClass? selectedClass = selectableClasses
      .where((c) => c.id == initialStudent?.classId)
      .firstOrNull;
  if (selectedClass == null &&
      defaultClass != null &&
      (!juniorOnly || defaultClass.level <= 8)) {
    selectedClass =
        selectableClasses.where((c) => c.id == defaultClass.id).firstOrNull ??
            defaultClass;
  }
  selectedClass ??= selectableClasses.firstOrNull;

  return showDialog<void>(
    context: context,
    builder: (ctx) {
      return StatefulBuilder(
        builder: (ctx, setState) {
          final isValid = nameController.text.trim().length >= 2 &&
              rollController.text.trim().isNotEmpty &&
              selectedClass != null;

          return AlertDialog(
            title: Text(initialStudent == null ? 'Add Student' : 'Edit Student'),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  TextField(
                    key: const Key('admin_student_name_input'),
                    controller: nameController,
                    onChanged: (_) => setState(() {}),
                    decoration: const InputDecoration(
                      labelText: 'Full Name',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextField(
                    key: const Key('admin_student_roll_input'),
                    controller: rollController,
                    onChanged: (_) => setState(() {}),
                    decoration: const InputDecoration(
                      labelText: 'Roll Number',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text('Gender', style: Theme.of(ctx).textTheme.labelLarge),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 8,
                    children: Gender.values.map((g) {
                      return ChoiceChip(
                        label: Text(g.label),
                        selected: gender == g,
                        onSelected: (_) => setState(() => gender = g),
                      );
                    }).toList(),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    juniorOnly ? 'Junior Class (1–8)' : 'Class',
                    style: Theme.of(ctx).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: selectableClasses.map((sc) {
                      return ChoiceChip(
                        label: Text(sc.displayTitle),
                        selected: selectedClass?.id == sc.id,
                        onSelected: (_) => setState(() => selectedClass = sc),
                      );
                    }).toList(),
                  ),
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(ctx).pop(),
                child: const Text('Cancel'),
              ),
              FilledButton(
                key: const Key('admin_save_student_button'),
                onPressed: isValid
                    ? () {
                        final cls = selectedClass!;
                        final fullName = nameController.text.trim();
                        final rollNumber = rollController.text.trim();
                        Navigator.of(ctx).pop();
                        onSave(fullName, rollNumber, cls, gender);
                      }
                    : null,
                child: const Text('Save'),
              ),
            ],
          );
        },
      );
    },
  );
}

Future<void> showTeacherEditorDialog({
  required BuildContext context,
  TeacherUser? initialTeacher,
  required List<SchoolClass> classes,
  required void Function(
    String fullName,
    String email,
    String subject,
    Gender gender,
    List<String> classIds,
  ) onSaveNew,
  required void Function(String teacherId, List<String> classIds)
      onUpdateAssignments,
}) {
  final nameController =
      TextEditingController(text: initialTeacher?.fullName ?? '');
  final emailController =
      TextEditingController(text: initialTeacher?.email ?? '');
  final subjectController =
      TextEditingController(text: initialTeacher?.subject ?? '');
  var gender = initialTeacher?.genderEnum ?? Gender.male;
  final assignedIds = <String>{
    ...?initialTeacher?.assignedClassIds,
  };

  return showDialog<void>(
    context: context,
    builder: (ctx) {
      return StatefulBuilder(
        builder: (ctx, setState) {
          final isValid = initialTeacher != null ||
              (nameController.text.trim().length >= 2 &&
                  emailController.text.trim().length >= 3);

          return AlertDialog(
            title: Text(
              initialTeacher == null
                  ? 'Add Teacher'
                  : 'Assign Classes • ${initialTeacher.fullName}',
            ),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (initialTeacher == null) ...[
                    TextField(
                      key: const Key('admin_teacher_name_input'),
                      controller: nameController,
                      onChanged: (_) => setState(() {}),
                      decoration: const InputDecoration(
                        labelText: 'Full Name',
                        border: OutlineInputBorder(),
                      ),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      key: const Key('admin_teacher_email_input'),
                      controller: emailController,
                      onChanged: (_) => setState(() {}),
                      keyboardType: TextInputType.emailAddress,
                      decoration: const InputDecoration(
                        labelText: 'Google Email',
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
                    const SizedBox(height: 10),
                    Wrap(
                      spacing: 8,
                      children: Gender.values.map((g) {
                        return ChoiceChip(
                          label: Text(g.label),
                          selected: gender == g,
                          onSelected: (_) => setState(() => gender = g),
                        );
                      }).toList(),
                    ),
                    const SizedBox(height: 12),
                  ],
                  Text(
                    'Assigned Classes',
                    style: Theme.of(ctx).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: classes.map((sc) {
                      final selected = assignedIds.contains(sc.id);
                      return FilterChip(
                        label: Text(sc.displayTitle),
                        selected: selected,
                        onSelected: (checked) => setState(() {
                          if (checked) {
                            assignedIds.add(sc.id);
                          } else {
                            assignedIds.remove(sc.id);
                          }
                        }),
                      );
                    }).toList(),
                  ),
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(ctx).pop(),
                child: const Text('Cancel'),
              ),
              FilledButton(
                key: const Key('admin_save_teacher_button'),
                onPressed: isValid
                    ? () {
                        final name = nameController.text.trim();
                        final email = emailController.text.trim();
                        final subject = subjectController.text.trim();
                        final ids = assignedIds.toList();
                        Navigator.of(ctx).pop();
                        if (initialTeacher == null) {
                          onSaveNew(name, email, subject, gender, ids);
                        } else {
                          onUpdateAssignments(initialTeacher.id, ids);
                        }
                      }
                    : null,
                child: const Text('Save'),
              ),
            ],
          );
        },
      );
    },
  );
}
