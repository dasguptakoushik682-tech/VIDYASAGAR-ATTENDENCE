import 'dart:convert';
import 'dart:developer' as developer;
import 'package:cloud_firestore/cloud_firestore.dart';
import 'package:firebase_auth/firebase_auth.dart';

enum OperationType {
  create('create'),
  update('update'),
  delete('delete'),
  list('list'),
  get('get'),
  write('write');

  final String value;
  const OperationType(this.value);
}

String handleFirestoreError(
  Object error,
  OperationType operationType,
  String? path,
) {
  final currentUser = FirebaseAuth.instance.currentUser;
  final providerInfo = (currentUser?.providerData ?? const [])
      .map((p) => {'providerId': p.providerId, 'email': p.email})
      .toList();

  final payload = {
    'error': error.toString(),
    'operationType': operationType.value,
    'path': path,
    'authInfo': {
      'userId': currentUser?.uid,
      'email': currentUser?.email,
      'emailVerified': currentUser?.emailVerified,
      'tenantId': currentUser?.tenantId,
      'providerInfo': providerInfo,
    },
  };
  final jsonString = jsonEncode(payload);
  developer.log('Firestore Error: $jsonString', name: 'FirestoreError');
  return jsonString;
}

String toReadableFirestoreMessage(Object error) {
  if (error is FirebaseException) {
    switch (error.code) {
      case 'permission-denied':
        return 'Access denied for this action. Please verify your role permissions.';
      case 'unavailable':
        return 'Network unavailable. Changes will sync once back online.';
      case 'not-found':
        return 'Requested record was not found.';
      default:
        return error.message ?? 'Operation failed (${error.code})';
    }
  }
  if (error is ArgumentError) {
    return error.message?.toString() ?? error.toString();
  }
  if (error is StateError) {
    return error.message;
  }
  return error.toString().replaceFirst('Exception: ', '');
}
