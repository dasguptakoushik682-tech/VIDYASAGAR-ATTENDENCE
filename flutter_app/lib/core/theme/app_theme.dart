import 'package:flutter/material.dart';

class VidyasagarColors {
  // Light Palette - Warm Ivory & Deep Academic Navy + Saffron Gold
  static const Color lightPrimary = Color(0xFF102A43);
  static const Color lightOnPrimary = Color(0xFFFFFFFF);
  static const Color lightPrimaryContainer = Color(0xFFD9E6F5);
  static const Color lightOnPrimaryContainer = Color(0xFF0A1C2E);

  static const Color lightSecondary = Color(0xFFB45309);
  static const Color lightOnSecondary = Color(0xFFFFFFFF);
  static const Color lightSecondaryContainer = Color(0xFFFEF3C7);
  static const Color lightOnSecondaryContainer = Color(0xFF451A03);

  static const Color lightTertiary = Color(0xFF047857);
  static const Color lightOnTertiary = Color(0xFFFFFFFF);
  static const Color lightTertiaryContainer = Color(0xFFD1FAE5);
  static const Color lightOnTertiaryContainer = Color(0xFF022C22);

  static const Color lightError = Color(0xFFDC2626);
  static const Color lightOnError = Color(0xFFFFFFFF);
  static const Color lightErrorContainer = Color(0xFFFEE2E2);
  static const Color lightOnErrorContainer = Color(0xFF7F1D1D);

  static const Color lightBackground = Color(0xFFF6F7FA);
  static const Color lightOnBackground = Color(0xFF0F172A);
  static const Color lightSurface = Color(0xFFFFFFFF);
  static const Color lightOnSurface = Color(0xFF0F172A);
  static const Color lightSurfaceVariant = Color(0xFFE8EEF5);
  static const Color lightOnSurfaceVariant = Color(0xFF475569);
  static const Color lightOutline = Color(0xFFCBD5E1);

  // Dark Palette - Midnight Indigo & Warm Amber Gold
  static const Color darkPrimary = Color(0xFF7CC4FA);
  static const Color darkOnPrimary = Color(0xFF06253E);
  static const Color darkPrimaryContainer = Color(0xFF1A3A5C);
  static const Color darkOnPrimaryContainer = Color(0xFFD9ECFF);

  static const Color darkSecondary = Color(0xFFFBBF24);
  static const Color darkOnSecondary = Color(0xFF422006);
  static const Color darkSecondaryContainer = Color(0xFF5C3409);
  static const Color darkOnSecondaryContainer = Color(0xFFFEF3C7);

  static const Color darkTertiary = Color(0xFF34D399);
  static const Color darkOnTertiary = Color(0xFF022C22);
  static const Color darkTertiaryContainer = Color(0xFF064E3B);
  static const Color darkOnTertiaryContainer = Color(0xFFA7F3D0);

  static const Color darkError = Color(0xFFF87171);
  static const Color darkOnError = Color(0xFF450A0A);
  static const Color darkErrorContainer = Color(0xFF7F1D1D);
  static const Color darkOnErrorContainer = Color(0xFFFEE2E2);

  static const Color darkBackground = Color(0xFF0B1420);
  static const Color darkOnBackground = Color(0xFFF1F5F9);
  static const Color darkSurface = Color(0xFF121E2E);
  static const Color darkOnSurface = Color(0xFFF1F5F9);
  static const Color darkSurfaceVariant = Color(0xFF1E2D42);
  static const Color darkOnSurfaceVariant = Color(0xFF94A3B8);
  static const Color darkOutline = Color(0xFF334155);
}

class AppTheme {
  static const String monoFontFamily = 'JetBrainsMono';

  static const TextTheme _baseTypography = TextTheme(
    headlineLarge: TextStyle(
      fontFamily: 'SpaceGrotesk',
      fontWeight: FontWeight.w700,
    ),
    headlineMedium: TextStyle(
      fontFamily: 'SpaceGrotesk',
      fontWeight: FontWeight.w700,
    ),
    headlineSmall: TextStyle(
      fontFamily: 'SpaceGrotesk',
      fontWeight: FontWeight.w700,
    ),
    titleLarge: TextStyle(
      fontFamily: 'SpaceGrotesk',
      fontWeight: FontWeight.w700,
    ),
    titleMedium: TextStyle(
      fontFamily: 'PlusJakartaSans',
      fontWeight: FontWeight.w600,
    ),
    titleSmall: TextStyle(
      fontFamily: 'PlusJakartaSans',
      fontWeight: FontWeight.w600,
    ),
    bodyLarge: TextStyle(fontFamily: 'PlusJakartaSans'),
    bodyMedium: TextStyle(fontFamily: 'PlusJakartaSans'),
    bodySmall: TextStyle(fontFamily: 'PlusJakartaSans'),
    labelLarge: TextStyle(
      fontFamily: 'PlusJakartaSans',
      fontWeight: FontWeight.w600,
    ),
    labelMedium: TextStyle(
      fontFamily: 'PlusJakartaSans',
      fontWeight: FontWeight.w600,
    ),
    labelSmall: TextStyle(
      fontFamily: 'PlusJakartaSans',
      fontWeight: FontWeight.w500,
    ),
  );

  static ThemeData light() {
    const scheme = ColorScheme(
      brightness: Brightness.light,
      primary: VidyasagarColors.lightPrimary,
      onPrimary: VidyasagarColors.lightOnPrimary,
      primaryContainer: VidyasagarColors.lightPrimaryContainer,
      onPrimaryContainer: VidyasagarColors.lightOnPrimaryContainer,
      secondary: VidyasagarColors.lightSecondary,
      onSecondary: VidyasagarColors.lightOnSecondary,
      secondaryContainer: VidyasagarColors.lightSecondaryContainer,
      onSecondaryContainer: VidyasagarColors.lightOnSecondaryContainer,
      tertiary: VidyasagarColors.lightTertiary,
      onTertiary: VidyasagarColors.lightOnTertiary,
      tertiaryContainer: VidyasagarColors.lightTertiaryContainer,
      onTertiaryContainer: VidyasagarColors.lightOnTertiaryContainer,
      error: VidyasagarColors.lightError,
      onError: VidyasagarColors.lightOnError,
      errorContainer: VidyasagarColors.lightErrorContainer,
      onErrorContainer: VidyasagarColors.lightOnErrorContainer,
      surface: VidyasagarColors.lightSurface,
      onSurface: VidyasagarColors.lightOnSurface,
      surfaceContainerHighest: VidyasagarColors.lightSurfaceVariant,
      onSurfaceVariant: VidyasagarColors.lightOnSurfaceVariant,
      outline: VidyasagarColors.lightOutline,
    );
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      scaffoldBackgroundColor: VidyasagarColors.lightBackground,
      fontFamily: 'PlusJakartaSans',
      textTheme: _baseTypography.apply(
        bodyColor: VidyasagarColors.lightOnSurface,
        displayColor: VidyasagarColors.lightOnSurface,
      ),
      cardTheme: CardThemeData(
        color: VidyasagarColors.lightSurface,
        elevation: 1,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      ),
      inputDecorationTheme: InputDecorationTheme(
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
      ),
    );
  }

  static ThemeData dark() {
    const scheme = ColorScheme(
      brightness: Brightness.dark,
      primary: VidyasagarColors.darkPrimary,
      onPrimary: VidyasagarColors.darkOnPrimary,
      primaryContainer: VidyasagarColors.darkPrimaryContainer,
      onPrimaryContainer: VidyasagarColors.darkOnPrimaryContainer,
      secondary: VidyasagarColors.darkSecondary,
      onSecondary: VidyasagarColors.darkOnSecondary,
      secondaryContainer: VidyasagarColors.darkSecondaryContainer,
      onSecondaryContainer: VidyasagarColors.darkOnSecondaryContainer,
      tertiary: VidyasagarColors.darkTertiary,
      onTertiary: VidyasagarColors.darkOnTertiary,
      tertiaryContainer: VidyasagarColors.darkTertiaryContainer,
      onTertiaryContainer: VidyasagarColors.darkOnTertiaryContainer,
      error: VidyasagarColors.darkError,
      onError: VidyasagarColors.darkOnError,
      errorContainer: VidyasagarColors.darkErrorContainer,
      onErrorContainer: VidyasagarColors.darkOnErrorContainer,
      surface: VidyasagarColors.darkSurface,
      onSurface: VidyasagarColors.darkOnSurface,
      surfaceContainerHighest: VidyasagarColors.darkSurfaceVariant,
      onSurfaceVariant: VidyasagarColors.darkOnSurfaceVariant,
      outline: VidyasagarColors.darkOutline,
    );
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      scaffoldBackgroundColor: VidyasagarColors.darkBackground,
      fontFamily: 'PlusJakartaSans',
      textTheme: _baseTypography.apply(
        bodyColor: VidyasagarColors.darkOnSurface,
        displayColor: VidyasagarColors.darkOnSurface,
      ),
      cardTheme: CardThemeData(
        color: VidyasagarColors.darkSurface,
        elevation: 1,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      ),
      inputDecorationTheme: InputDecorationTheme(
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
      ),
    );
  }
}
