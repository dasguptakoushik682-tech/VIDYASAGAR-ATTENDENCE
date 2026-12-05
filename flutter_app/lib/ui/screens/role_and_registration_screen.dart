import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import '../../models/models.dart';
import '../widgets/common_widgets.dart';

class RoleAndRegistrationScreen extends StatefulWidget {
  final String defaultName;
  final String userEmail;
  final List<SchoolClass> classes;
  final ThemeModeOption currentTheme;
  final bool isFirstAdminSetup;
  final bool isBusy;
  final String? errorMessage;
  final VoidCallback onClearError;
  final ValueChanged<ThemeModeOption> onSelectTheme;
  final void Function(String accessCode, String fullName, String email)
      onVerifyAdmin;
  final void Function(
    String accessCode,
    String fullName,
    String subject,
    Gender gender,
    XFile? pickedPhoto,
  ) onVerifyTeacher;
  final void Function(
    String fullName,
    String rollNumber,
    int classLevel,
    String section,
    Gender gender,
    XFile? pickedPhoto,
    SchoolClass? existingClass,
  ) onRegisterStudent;
  final VoidCallback onSignOut;

  const RoleAndRegistrationScreen({
    super.key,
    required this.defaultName,
    required this.userEmail,
    required this.classes,
    required this.currentTheme,
    this.isFirstAdminSetup = false,
    required this.isBusy,
    required this.errorMessage,
    required this.onClearError,
    required this.onSelectTheme,
    required this.onVerifyAdmin,
    required this.onVerifyTeacher,
    required this.onRegisterStudent,
    required this.onSignOut,
  });

  @override
  State<RoleAndRegistrationScreen> createState() =>
      _RoleAndRegistrationScreenState();
}

class _RoleAndRegistrationScreenState extends State<RoleAndRegistrationScreen> {
  UserRole? _selectedRole;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return PopScope(
      canPop: _selectedRole == null,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && _selectedRole != null) {
          widget.onClearError();
          setState(() => _selectedRole = null);
        }
      },
      child: Scaffold(
        appBar: InstituteTopBar(
          title: 'Vidyasagar Institute',
          subtitle: widget.userEmail.isEmpty ? 'Account Setup' : widget.userEmail,
          onOpenThemePicker: () => showThemeSwitcherSheet(
            context: context,
            currentTheme: widget.currentTheme,
            onSelectTheme: widget.onSelectTheme,
          ),
          onSignOut: widget.onSignOut,
        ),
        body: SafeArea(
          child: AdaptiveConstrainedBody(
            maxWidth: 600,
            child: SingleChildScrollView(
              padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (widget.errorMessage != null) ...[
                    FeedbackBanner(
                      feedback: FeedbackMessage(false, widget.errorMessage!),
                      onDismiss: widget.onClearError,
                    ),
                    const SizedBox(height: 14),
                  ],
                  if (_selectedRole == null) ...[
                    if (widget.isFirstAdminSetup) ...[
                      _CreateFirstAdminCard(
                        defaultName: widget.defaultName,
                        defaultEmail: widget.userEmail,
                        isBusy: widget.isBusy,
                        onSubmit: widget.onVerifyAdmin,
                      ),
                      const SizedBox(height: 16),
                      Text(
                        'Or choose another role',
                        style: textTheme.titleMedium
                            ?.copyWith(fontWeight: FontWeight.bold),
                      ),
                    ] else
                      Text(
                        'Choose Your Role',
                        style: textTheme.headlineSmall
                            ?.copyWith(fontWeight: FontWeight.bold),
                      ),
                    const SizedBox(height: 6),
                    Text(
                      'One-time setup. Admin & Teacher portals require the institute access code.',
                      style: textTheme.bodyMedium
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                    const SizedBox(height: 14),
                    _RoleChoiceCard(
                      icon: Icons.school,
                      title: 'Student',
                      subtitle:
                          'Complete one-time registration, view attendance calendar, classmates, and submit Senior OTP.',
                      badge: 'No code required',
                      onTap: () {
                        widget.onClearError();
                        setState(() => _selectedRole = UserRole.student);
                      },
                    ),
                    const SizedBox(height: 12),
                    _RoleChoiceCard(
                      icon: Icons.badge,
                      title: 'Teacher',
                      subtitle:
                          'Mark Junior Classes (1–8) manually, generate Senior Class (9–12) daily OTPs & reports.',
                      badge: 'Access Code Required',
                      onTap: () {
                        widget.onClearError();
                        setState(() => _selectedRole = UserRole.teacher);
                      },
                    ),
                    const SizedBox(height: 12),
                    _RoleChoiceCard(
                      icon: Icons.admin_panel_settings,
                      title: 'Admin',
                      subtitle:
                          'Manage students, teachers, classes, analytics, defaulters & institute reports.',
                      badge: 'Access Code Required',
                      onTap: () {
                        widget.onClearError();
                        setState(() => _selectedRole = UserRole.admin);
                      },
                    ),
                  ] else ...[
                    Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton.icon(
                        onPressed: () {
                          widget.onClearError();
                          setState(() => _selectedRole = null);
                        },
                        icon: const Icon(Icons.arrow_back),
                        label: const Text('Change Role'),
                      ),
                    ),
                    const SizedBox(height: 8),
                    switch (_selectedRole!) {
                      UserRole.admin => _AccessCodeVerificationCard(
                          roleTitle: widget.isFirstAdminSetup
                              ? 'Create First Admin'
                              : 'Admin Verification',
                          defaultName: widget.defaultName,
                          defaultEmail: widget.userEmail,
                          includeEmailField: true,
                          includeTeacherFields: false,
                          isBusy: widget.isBusy,
                          onSubmit: (code, name, gmail, _, __, ___) =>
                              widget.onVerifyAdmin(code, name, gmail),
                        ),
                      UserRole.teacher => _AccessCodeVerificationCard(
                          roleTitle: 'Teacher Verification',
                          defaultName: widget.defaultName,
                          defaultEmail: widget.userEmail,
                          includeEmailField: false,
                          includeTeacherFields: true,
                          isBusy: widget.isBusy,
                          onSubmit: (code, name, _, subject, gender, photo) =>
                              widget.onVerifyTeacher(
                                  code, name, subject, gender, photo),
                        ),
                      UserRole.student => _StudentRegistrationForm(
                          defaultName: widget.defaultName,
                          classes: widget.classes,
                          isBusy: widget.isBusy,
                          onSubmit: widget.onRegisterStudent,
                        ),
                    },
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _RoleChoiceCard extends StatelessWidget {
  final IconData icon;
  final String title;
  final String subtitle;
  final String badge;
  final VoidCallback onTap;

  const _RoleChoiceCard({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.badge,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Card(
      elevation: 2,
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              Container(
                width: 52,
                height: 52,
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(16),
                ),
                child: Icon(icon, color: scheme.onPrimaryContainer, size: 28),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Text(
                          title,
                          style: textTheme.titleMedium
                              ?.copyWith(fontWeight: FontWeight.bold),
                        ),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 8,
                            vertical: 3,
                          ),
                          decoration: BoxDecoration(
                            color: scheme.secondaryContainer,
                            borderRadius: BorderRadius.circular(10),
                          ),
                          child: Text(
                            badge,
                            style: textTheme.labelSmall?.copyWith(
                              color: scheme.onSecondaryContainer,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 4),
                    Text(
                      subtitle,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _CreateFirstAdminCard extends StatefulWidget {
  final String defaultName;
  final String defaultEmail;
  final bool isBusy;
  final void Function(String code, String fullName, String gmail) onSubmit;

  const _CreateFirstAdminCard({
    required this.defaultName,
    required this.defaultEmail,
    required this.isBusy,
    required this.onSubmit,
  });

  @override
  State<_CreateFirstAdminCard> createState() => _CreateFirstAdminCardState();
}

class _CreateFirstAdminCardState extends State<_CreateFirstAdminCard> {
  late final TextEditingController _nameCtrl;
  late final TextEditingController _emailCtrl;
  final TextEditingController _codeCtrl = TextEditingController();
  bool _showCode = false;

  @override
  void initState() {
    super.initState();
    _nameCtrl = TextEditingController(text: widget.defaultName);
    _emailCtrl = TextEditingController(text: widget.defaultEmail);
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _emailCtrl.dispose();
    _codeCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final canSubmit = !widget.isBusy &&
        _nameCtrl.text.trim().length >= 2 &&
        _emailCtrl.text.contains('@') &&
        _codeCtrl.text.trim().isNotEmpty;

    return Card(
      color: scheme.primaryContainer.withValues(alpha: 0.55),
      elevation: 2,
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Icon(Icons.admin_panel_settings, color: scheme.primary),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'Welcome — Create First Admin',
                    style: textTheme.titleLarge?.copyWith(
                      fontWeight: FontWeight.bold,
                      color: scheme.primary,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(
              'No institute administrator exists yet. Set up the first Admin account to initialize Vidyasagar Attendance.',
              style:
                  textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _nameCtrl,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(labelText: 'Full Name'),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _emailCtrl,
              keyboardType: TextInputType.emailAddress,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(labelText: 'Gmail'),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _codeCtrl,
              obscureText: !_showCode,
              onChanged: (_) => setState(() {}),
              decoration: InputDecoration(
                labelText: 'Access Code',
                suffixIcon: IconButton(
                  tooltip: _showCode ? 'Hide access code' : 'Show access code',
                  onPressed: () => setState(() => _showCode = !_showCode),
                  icon: Icon(
                      _showCode ? Icons.visibility_off : Icons.visibility),
                ),
              ),
            ),
            const SizedBox(height: 14),
            FilledButton(
              key: const Key('create_first_admin_submit'),
              onPressed: canSubmit
                  ? () => widget.onSubmit(
                      _codeCtrl.text, _nameCtrl.text, _emailCtrl.text)
                  : null,
              style: FilledButton.styleFrom(
                minimumSize: const Size.fromHeight(50),
              ),
              child: widget.isBusy
                  ? const Text('Creating First Admin…')
                  : const Text('Create First Admin'),
            ),
          ],
        ),
      ),
    );
  }
}

class _AccessCodeVerificationCard extends StatefulWidget {
  final String roleTitle;
  final String defaultName;
  final String defaultEmail;
  final bool includeEmailField;
  final bool includeTeacherFields;
  final bool isBusy;
  final void Function(
    String code,
    String fullName,
    String email,
    String subject,
    Gender gender,
    XFile? pickedPhoto,
  ) onSubmit;

  const _AccessCodeVerificationCard({
    required this.roleTitle,
    required this.defaultName,
    required this.defaultEmail,
    required this.includeEmailField,
    required this.includeTeacherFields,
    required this.isBusy,
    required this.onSubmit,
  });

  @override
  State<_AccessCodeVerificationCard> createState() =>
      _AccessCodeVerificationCardState();
}

class _AccessCodeVerificationCardState
    extends State<_AccessCodeVerificationCard> {
  late final TextEditingController _nameCtrl;
  late final TextEditingController _emailCtrl;
  final TextEditingController _subjectCtrl = TextEditingController();
  final TextEditingController _codeCtrl = TextEditingController();
  Gender _gender = Gender.male;
  XFile? _pickedFile;
  Uint8List? _pickedBytes;
  bool _showCode = false;

  @override
  void initState() {
    super.initState();
    _nameCtrl = TextEditingController(text: widget.defaultName);
    _emailCtrl = TextEditingController(text: widget.defaultEmail);
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _emailCtrl.dispose();
    _subjectCtrl.dispose();
    _codeCtrl.dispose();
    super.dispose();
  }

  Future<void> _pickPhoto() async {
    final picked =
        await ImagePicker().pickImage(source: ImageSource.gallery);
    if (picked == null) return;
    final bytes = await picked.readAsBytes();
    if (!mounted) return;
    setState(() {
      _pickedFile = picked;
      _pickedBytes = bytes;
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final canSubmit = !widget.isBusy &&
        _nameCtrl.text.trim().length >= 2 &&
        _codeCtrl.text.trim().isNotEmpty;

    return Card(
      elevation: 2,
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Icon(Icons.lock, color: scheme.secondary),
                const SizedBox(width: 8),
                Text(
                  widget.roleTitle,
                  style: textTheme.titleLarge
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(
              'Enter the Institute Access Code once. Your verified role is saved permanently to your account.',
              style:
                  textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            if (widget.includeTeacherFields) ...[
              Row(
                children: [
                  _PickedAvatarPreview(
                    bytes: _pickedBytes,
                    gender: _gender,
                    size: 64,
                  ),
                  const SizedBox(width: 12),
                  OutlinedButton.icon(
                    onPressed: _pickPhoto,
                    icon: const Icon(Icons.photo_camera, size: 18),
                    label: Text(_pickedFile == null
                        ? 'Upload Photo (Optional)'
                        : 'Change Photo'),
                  ),
                ],
              ),
              const SizedBox(height: 12),
            ],
            TextField(
              controller: _nameCtrl,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(labelText: 'Full Name'),
            ),
            if (widget.includeEmailField) ...[
              const SizedBox(height: 10),
              TextField(
                controller: _emailCtrl,
                keyboardType: TextInputType.emailAddress,
                decoration: const InputDecoration(labelText: 'Gmail'),
              ),
            ],
            if (widget.includeTeacherFields) ...[
              const SizedBox(height: 10),
              TextField(
                controller: _subjectCtrl,
                decoration: const InputDecoration(
                    labelText: 'Primary Subject (Optional)'),
              ),
              const SizedBox(height: 10),
              Wrap(
                spacing: 10,
                children: Gender.values
                    .map((g) => FilterChip(
                          selected: _gender == g,
                          onSelected: (_) => setState(() => _gender = g),
                          label: Text(g.label),
                        ))
                    .toList(),
              ),
            ],
            const SizedBox(height: 10),
            TextField(
              controller: _codeCtrl,
              obscureText: !_showCode,
              onChanged: (_) => setState(() {}),
              decoration: InputDecoration(
                labelText: 'Institute Access Code',
                suffixIcon: IconButton(
                  tooltip: _showCode ? 'Hide access code' : 'Show access code',
                  onPressed: () => setState(() => _showCode = !_showCode),
                  icon: Icon(
                      _showCode ? Icons.visibility_off : Icons.visibility),
                ),
              ),
            ),
            const SizedBox(height: 14),
            FilledButton(
              onPressed: canSubmit
                  ? () => widget.onSubmit(
                        _codeCtrl.text,
                        _nameCtrl.text,
                        _emailCtrl.text,
                        _subjectCtrl.text,
                        _gender,
                        _pickedFile,
                      )
                  : null,
              style: FilledButton.styleFrom(
                minimumSize: const Size.fromHeight(50),
              ),
              child: widget.isBusy
                  ? const Text('Verifying…')
                  : const Text('Verify & Continue'),
            ),
          ],
        ),
      ),
    );
  }
}

class _StudentRegistrationForm extends StatefulWidget {
  final String defaultName;
  final List<SchoolClass> classes;
  final bool isBusy;
  final void Function(
    String fullName,
    String rollNumber,
    int classLevel,
    String section,
    Gender gender,
    XFile? pickedPhoto,
    SchoolClass? existingClass,
  ) onSubmit;

  const _StudentRegistrationForm({
    required this.defaultName,
    required this.classes,
    required this.isBusy,
    required this.onSubmit,
  });

  @override
  State<_StudentRegistrationForm> createState() =>
      _StudentRegistrationFormState();
}

class _StudentRegistrationFormState extends State<_StudentRegistrationForm> {
  late final TextEditingController _nameCtrl;
  final TextEditingController _rollCtrl = TextEditingController();
  int _selectedLevel = 9;
  String _selectedSection = 'A';
  Gender _gender = Gender.male;
  XFile? _pickedFile;
  Uint8List? _pickedBytes;

  @override
  void initState() {
    super.initState();
    _nameCtrl = TextEditingController(text: widget.defaultName);
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _rollCtrl.dispose();
    super.dispose();
  }

  Future<void> _pickPhoto() async {
    final picked =
        await ImagePicker().pickImage(source: ImageSource.gallery);
    if (picked == null) return;
    final bytes = await picked.readAsBytes();
    if (!mounted) return;
    setState(() {
      _pickedFile = picked;
      _pickedBytes = bytes;
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    SchoolClass? matchingClass;
    for (final c in widget.classes) {
      if (c.level == _selectedLevel &&
          c.section.toLowerCase() == _selectedSection.toLowerCase()) {
        matchingClass = c;
        break;
      }
    }
    final modePreview = AttendanceMode.fromLevel(_selectedLevel);
    final canSubmit = !widget.isBusy &&
        _nameCtrl.text.trim().length >= 2 &&
        _rollCtrl.text.trim().isNotEmpty;

    return Card(
      elevation: 2,
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Student One-Time Registration',
              style:
                  textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 6),
            Text(
              "If you don't upload a photo, a gender-based Vidyasagar avatar is generated automatically.",
              style:
                  textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                _PickedAvatarPreview(
                  bytes: _pickedBytes,
                  gender: _gender,
                  size: 72,
                ),
                const SizedBox(width: 14),
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    OutlinedButton.icon(
                      onPressed: _pickPhoto,
                      icon: const Icon(Icons.photo_camera, size: 18),
                      label: Text(_pickedFile == null
                          ? 'Upload Photo (Optional)'
                          : 'Change Photo'),
                    ),
                    if (_pickedFile != null)
                      TextButton(
                        onPressed: () => setState(() {
                          _pickedFile = null;
                          _pickedBytes = null;
                        }),
                        child: const Text('Use Default Avatar'),
                      ),
                  ],
                ),
              ],
            ),
            const SizedBox(height: 14),
            TextField(
              controller: _nameCtrl,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(labelText: 'Full Name *'),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _rollCtrl,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(
                labelText: 'Roll Number * (e.g. 9A-12)',
              ),
            ),
            const SizedBox(height: 14),
            Text('Gender *', style: textTheme.labelLarge),
            const SizedBox(height: 6),
            Wrap(
              spacing: 10,
              children: Gender.values
                  .map((g) => FilterChip(
                        selected: _gender == g,
                        onSelected: (_) => setState(() => _gender = g),
                        label: Text(g.label),
                      ))
                  .toList(),
            ),
            const SizedBox(height: 14),
            Text('Select Class (1–12) *', style: textTheme.labelLarge),
            const SizedBox(height: 6),
            Wrap(
              spacing: 8,
              runSpacing: 4,
              children: List.generate(12, (idx) {
                final lvl = idx + 1;
                return FilterChip(
                  selected: _selectedLevel == lvl,
                  onSelected: (_) => setState(() => _selectedLevel = lvl),
                  label: Text('Class $lvl'),
                );
              }),
            ),
            const SizedBox(height: 10),
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                color: scheme.secondaryContainer.withValues(alpha: 0.7),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Text(
                modePreview == AttendanceMode.otp
                    ? 'Class $_selectedLevel is a Senior Class: Daily 4-digit OTP attendance enabled.'
                    : 'Class $_selectedLevel is a Junior Class: Teacher marks manual attendance.',
                style: textTheme.bodySmall?.copyWith(
                  color: scheme.onSecondaryContainer,
                ),
              ),
            ),
            const SizedBox(height: 14),
            Text('Section *', style: textTheme.labelLarge),
            const SizedBox(height: 6),
            Wrap(
              spacing: 8,
              children: ['A', 'B', 'C']
                  .map((sec) => FilterChip(
                        selected: _selectedSection == sec,
                        onSelected: (_) =>
                            setState(() => _selectedSection = sec),
                        label: Text('Sec $sec'),
                      ))
                  .toList(),
            ),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: canSubmit
                  ? () => widget.onSubmit(
                        _nameCtrl.text,
                        _rollCtrl.text,
                        _selectedLevel,
                        _selectedSection,
                        _gender,
                        _pickedFile,
                        matchingClass,
                      )
                  : null,
              style: FilledButton.styleFrom(
                minimumSize: const Size.fromHeight(52),
              ),
              child: widget.isBusy
                  ? const Text('Registering…')
                  : const Text('Complete Registration'),
            ),
          ],
        ),
      ),
    );
  }
}

class _PickedAvatarPreview extends StatelessWidget {
  final Uint8List? bytes;
  final Gender gender;
  final double size;

  const _PickedAvatarPreview({
    required this.bytes,
    required this.gender,
    required this.size,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final asset = gender == Gender.female
        ? 'assets/images/img_avatar_female.jpg'
        : 'assets/images/img_avatar_male.jpg';
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        border: Border.all(color: scheme.primary, width: 2),
      ),
      child: ClipOval(
        child: bytes != null
            ? Image.memory(bytes!, fit: BoxFit.cover)
            : Image.asset(asset, fit: BoxFit.cover),
      ),
    );
  }
}
