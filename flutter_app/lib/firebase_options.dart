import 'package:cloud_firestore/cloud_firestore.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/foundation.dart'
    show TargetPlatform, defaultTargetPlatform, kIsWeb;

/// Mirrors the exact Firebase configuration in:
/// - app/google-services.json (project_id: gen-lang-client-0599956093)
/// - app/src/main/res/values/firebase_applet_config.xml (named Firestore DB)
class DefaultFirebaseOptions {
  static const String projectId = 'gen-lang-client-0599956093';
  static const String projectNumber = '992149417896';
  static const String storageBucket = 'gen-lang-client-0599956093.firebasestorage.app';
  static const String authDomain = 'gen-lang-client-0599956093.firebaseapp.com';

  /// Named Firestore database used across native Android, iOS, and Flutter Web clients.
  static const String firestoreDatabaseId =
      'ai-studio-android-vidyasag-76ba9523-150c-4825-a43a-5b74033fb2c4';

  /// Web OAuth Client ID from app/google-services.json (client_type: 3)
  static const String webClientId =
      '992149417896-jj4hiop1ltbbbudtr4on63sv12nt0anh.apps.googleusercontent.com';

  static FirebaseOptions get currentPlatform {
    if (kIsWeb) {
      return web;
    }
    switch (defaultTargetPlatform) {
      case TargetPlatform.android:
        return android;
      case TargetPlatform.iOS:
        return ios;
      default:
        throw UnsupportedError(
          'Unsupported platform $defaultTargetPlatform for VIDYASAGAR ATTENDANCE APP.',
        );
    }
  }

  // Exact Web Firebase configuration targeting the same shared project & named Firestore DB.
  // Can optionally be overridden at build time via --dart-define=WEB_FIREBASE_APP_ID=...
  static const FirebaseOptions web = FirebaseOptions(
    apiKey: String.fromEnvironment(
      'WEB_FIREBASE_API_KEY',
      defaultValue: 'AIzaSyB7rsXBHbXXiyTnepSHxxkIegxXI0au0bI',
    ),
    appId: String.fromEnvironment(
      'WEB_FIREBASE_APP_ID',
      defaultValue: '1:992149417896:web:vidyasagarattendanceweb',
    ),
    messagingSenderId: projectNumber,
    projectId: projectId,
    authDomain: authDomain,
    storageBucket: storageBucket,
  );

  // Exact Android client credentials from app/google-services.json
  static const FirebaseOptions android = FirebaseOptions(
    apiKey: 'AIzaSyB7rsXBHbXXiyTnepSHxxkIegxXI0au0bI',
    appId: '1:992149417896:android:b2ed1217ddaf0f885e779d',
    messagingSenderId: projectNumber,
    projectId: projectId,
    storageBucket: storageBucket,
  );

  /// iOS FirebaseOptions populated natively via ios/Runner/GoogleService-Info.plist
  /// when Firebase.initializeApp() runs without passing options on iOS, OR via
  /// flutterfire configure for the matching iOS bundle ID.
  static const FirebaseOptions ios = FirebaseOptions(
    apiKey: String.fromEnvironment(
      'IOS_FIREBASE_API_KEY',
      defaultValue: 'AIzaSyB7rsXBHbXXiyTnepSHxxkIegxXI0au0bI',
    ),
    appId: String.fromEnvironment(
      'IOS_FIREBASE_APP_ID',
      defaultValue: '1:992149417896:ios:REPLACE_WITH_IOS_APP_ID',
    ),
    messagingSenderId: projectNumber,
    projectId: projectId,
    storageBucket: storageBucket,
    iosClientId: String.fromEnvironment('IOS_CLIENT_ID', defaultValue: ''),
    iosBundleId: 'com.aistudio.vidyasagar.kqmzxp',
  );

  /// Shared Firestore handle bound to the exact named database ID.
  static FirebaseFirestore get firestore => FirebaseFirestore.instanceFor(
        app: Firebase.app(),
        databaseId: firestoreDatabaseId,
      );
}
