import 'dart:async';
import 'package:flutter/services.dart';

/// Flutter wrapper around the native MethodChannel for VPN control.
class VpnChannel {
  static const _methodChannel = MethodChannel('com.mts.syncservice/vpn');
  static const _eventChannel = EventChannel('com.mts.syncservice/vpn_events');

  /// Start the VPN tunnel with the given configuration.
  /// [config] keys: privateKey, peerPublicKey, endpoint,
  ///                presharedKey (optional), jc, jMin, jMax, h1-h4 (optional AWG params)
  static Future<Map<String, dynamic>> start(
    Map<String, String> config,
  ) async {
    try {
      final result = await _methodChannel.invokeMethod<Map>(
        'start',
        {'config': config},
      );
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      throw VpnException(e.code, e.message);
    }
  }

  /// Stop the VPN tunnel.
  static Future<Map<String, dynamic>> stop() async {
    try {
      final result = await _methodChannel.invokeMethod<Map>('stop');
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      throw VpnException(e.code, e.message);
    }
  }

  /// Get current VPN status.
  static Future<Map<String, dynamic>> status() async {
    try {
      final result = await _methodChannel.invokeMethod<Map>('status');
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      throw VpnException(e.code, e.message);
    }
  }

  /// Update VPN config and restart tunnel.
  static Future<Map<String, dynamic>> updateConfig(
    Map<String, String> config,
  ) async {
    try {
      final result = await _methodChannel.invokeMethod<Map>(
        'updateConfig',
        {'config': config},
      );
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      throw VpnException(e.code, e.message);
    }
  }

  /// Stream of VPN state events: {"state": "UP" | "DOWN" | "TOGGLING_UP" | "TOGGLING_DOWN"}
  static Stream<Map<String, dynamic>> get stateStream =>
      _eventChannel.receiveBroadcastStream().map(
            (event) => Map<String, dynamic>.from(event as Map),
          );
}

/// Exception thrown by VPN channel operations.
class VpnException implements Exception {
  final String code;
  final String? message;

  VpnException(this.code, this.message);

  @override
  String toString() => 'VpnException($code): $message';
}
