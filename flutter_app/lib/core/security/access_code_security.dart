import 'dart:convert';
import 'package:crypto/crypto.dart';

/// Matches native Android AccessCodeSecurity and firestore.rules expectedAccessCodeHash().
class AccessCodeSecurity {
  static const String expectedSha256 =
      '1ba8a6076efe6ceb73aa8f036b38e3567037626f118a3eeeff4c56ce6e86a066';

  static String sha256Hex(String input) {
    final bytes = utf8.encode(input);
    return sha256.convert(bytes).toString();
  }

  static String? verifyAndHash(String code) {
    final hashed = sha256Hex(code.trim());
    return hashed == expectedSha256 ? hashed : null;
  }
}
