import 'package:shared_preferences/shared_preferences.dart';
import '../models/models.dart';

class ThemePreferences {
  static const String _themeKey = 'theme_mode';
  static const String _suppressAutoSignInKey = 'suppress_auto_sign_in';

  Future<ThemeModeOption> loadLocalTheme() async {
    final prefs = await SharedPreferences.getInstance();
    return ThemeModeOption.fromRaw(prefs.getString(_themeKey));
  }

  Future<void> saveLocalTheme(ThemeModeOption mode) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_themeKey, mode.firestoreValue);
  }

  Future<bool> getSuppressAutoSignIn() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getBool(_suppressAutoSignInKey) ?? false;
  }

  Future<void> setSuppressAutoSignIn(bool suppress) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_suppressAutoSignInKey, suppress);
  }

  Future<void> resetAllForFactoryReset() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.clear();
    await prefs.setString(_themeKey, ThemeModeOption.system.firestoreValue);
    await prefs.setBool(_suppressAutoSignInKey, true);
  }
}
