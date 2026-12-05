import 'dart:async';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/foundation.dart'
    show TargetPlatform, defaultTargetPlatform, kIsWeb;
import 'package:google_sign_in/google_sign_in.dart';
import '../firebase_options.dart';

class AuthResult {
  final bool success;
  final bool cancelled;
  final String? errorMessage;

  const AuthResult({
    required this.success,
    this.cancelled = false,
    this.errorMessage,
  });
}

class AuthService {
  final FirebaseAuth _auth;
  GoogleSignIn? _googleSignIn;

  AuthService({
    FirebaseAuth? auth,
    GoogleSignIn? googleSignIn,
  })  : _auth = auth ?? FirebaseAuth.instance,
        _googleSignIn = googleSignIn;

  GoogleSignIn get _mobileGoogleSignIn => _googleSignIn ??= GoogleSignIn(
        scopes: const ['email', 'profile'],
        serverClientId: defaultTargetPlatform == TargetPlatform.android
            ? DefaultFirebaseOptions.webClientId
            : null,
      );

  Stream<User?> authStateChanges() => _auth.authStateChanges();
  User? get currentUser => _auth.currentUser;

  Future<bool> attemptSilentSignIn() async {
    if (_auth.currentUser != null) return true;
    if (kIsWeb) {
      // On Web, Firebase Auth persists the session in IndexedDB across reloads.
      try {
        final hydrated = await _auth
            .authStateChanges()
            .first
            .timeout(
              const Duration(seconds: 2),
              onTimeout: () => _auth.currentUser,
            );
        return hydrated != null;
      } catch (_) {
        return _auth.currentUser != null;
      }
    }
    try {
      final account = await _mobileGoogleSignIn.signInSilently();
      if (account == null) return false;
      final googleAuth = await account.authentication;
      if (googleAuth.idToken == null && googleAuth.accessToken == null) {
        return false;
      }
      final credential = GoogleAuthProvider.credential(
        idToken: googleAuth.idToken,
        accessToken: googleAuth.accessToken,
      );
      await _auth.signInWithCredential(credential);
      return true;
    } catch (_) {
      return false;
    }
  }

  Future<AuthResult> signInWithGoogle() async {
    try {
      if (kIsWeb) {
        final provider = GoogleAuthProvider()
          ..addScope('email')
          ..addScope('profile')
          ..setCustomParameters({'prompt': 'select_account'});
        await _auth.signInWithPopup(provider);
        return const AuthResult(success: true);
      }

      final account = await _mobileGoogleSignIn.signIn();
      if (account == null) {
        return const AuthResult(success: false, cancelled: true);
      }
      final googleAuth = await account.authentication;
      final credential = GoogleAuthProvider.credential(
        idToken: googleAuth.idToken,
        accessToken: googleAuth.accessToken,
      );
      await _auth.signInWithCredential(credential);
      return const AuthResult(success: true);
    } on FirebaseAuthException catch (e) {
      if (e.code == 'popup-closed-by-user' ||
          e.code == 'cancelled-popup-request') {
        return const AuthResult(success: false, cancelled: true);
      }
      if (e.code == 'popup-blocked') {
        return const AuthResult(
          success: false,
          errorMessage:
              'Sign-in popup was blocked by your browser. Allow popups for this site and try again.',
        );
      }
      if (e.code == 'unauthorized-domain') {
        return const AuthResult(
          success: false,
          errorMessage:
              'This web domain is not yet authorized in Firebase Auth. Add it in Firebase Console → Authentication → Authorized domains.',
        );
      }
      return AuthResult(
        success: false,
        errorMessage: e.message ?? 'Google authentication failed (${e.code})',
      );
    } catch (e) {
      return AuthResult(
        success: false,
        errorMessage: e.toString().replaceFirst('Exception: ', ''),
      );
    }
  }

  Future<void> signOutWithCleanup() async {
    if (!kIsWeb) {
      try {
        await _mobileGoogleSignIn.signOut();
      } catch (_) {
        // Ignore disconnect errors if account already revoked
      }
    }
    await _auth.signOut();
  }
}
