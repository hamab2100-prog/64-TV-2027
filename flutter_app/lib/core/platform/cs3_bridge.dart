import 'package:flutter/services.dart';

/// Stable, versioned contract between the Flutter UI and the Android CS3 host.
class Cs3BridgeException implements Exception {
  const Cs3BridgeException(this.code, this.message);

  final String code;
  final String message;

  @override
  String toString() => 'Cs3BridgeException($code): $message';
}

class Cs3RuntimeEvent {
  const Cs3RuntimeEvent({
    required this.type,
    this.requestId,
    this.pluginId,
    this.payload = const <String, dynamic>{},
  });

  final String type;
  final String? requestId;
  final String? pluginId;
  final Map<String, dynamic> payload;

  factory Cs3RuntimeEvent.fromMap(Map<Object?, Object?> value) {
    final version = value['version'];
    if (version != Cs3Bridge.contractVersion) {
      throw const Cs3BridgeException(
        'UNSUPPORTED_EVENT_VERSION',
        'The Android CS3 event version is not supported.',
      );
    }
    return Cs3RuntimeEvent(
      type: (value['type'] ?? 'unknown').toString(),
      requestId: value['requestId']?.toString(),
      pluginId: value['pluginId']?.toString(),
      payload: Map<String, dynamic>.from(
        value['payload'] as Map? ?? const <String, dynamic>{},
      ),
    );
  }
}

class Cs3Bridge {
  Cs3Bridge({
    MethodChannel? methodChannel,
    EventChannel? eventChannel,
  })  : _methodChannel = methodChannel ??
            const MethodChannel('com.sixtyfourtv/64tv_cs3'),
        _eventChannel = eventChannel ??
            const EventChannel('com.sixtyfourtv/64tv_cs3/events');

  static const int contractVersion = 1;
  static int _sequence = 0;

  final MethodChannel _methodChannel;
  final EventChannel _eventChannel;

  Stream<Cs3RuntimeEvent> get events => _eventChannel
      .receiveBroadcastStream(<String, Object?>{'version': contractVersion})
      .map((event) => Cs3RuntimeEvent.fromMap(
            Map<Object?, Object?>.from(event as Map),
          ));

  Future<Map<String, dynamic>> getRuntimeStatus() =>
      _invoke('getRuntimeStatus');

  Future<Map<String, dynamic>> listInstalledPlugins() =>
      _invoke('listInstalledPlugins');

  Future<Map<String, dynamic>> addPluginFromUrl(String url) =>
      _invoke('addPluginFromUrl', <String, Object?>{'url': url});

  Future<Map<String, dynamic>> addPluginFromFile(String uri) =>
      _invoke('addPluginFromFile', <String, Object?>{'uri': uri});

  Future<Map<String, dynamic>> removePlugin(String pluginId) =>
      _invoke('removePlugin', <String, Object?>{'pluginId': pluginId});

  Future<Map<String, dynamic>> setPluginEnabled(
    String pluginId, {
    required bool enabled,
  }) =>
      _invoke('setPluginEnabled', <String, Object?>{
        'pluginId': pluginId,
        'enabled': enabled,
      });

  Future<Map<String, dynamic>> refreshPlugin(String pluginId) =>
      _invoke('refreshPlugin', <String, Object?>{'pluginId': pluginId});

  Future<Map<String, dynamic>> getPluginSections(String pluginId) =>
      _invoke('getPluginSections', <String, Object?>{'pluginId': pluginId});

  Future<Map<String, dynamic>> getHomePage({
    String? pluginId,
    String? section,
  }) =>
      _invoke('getHomePage', <String, Object?>{
        'pluginId': pluginId,
        'section': section,
      });

  Future<Map<String, dynamic>> searchPlugin(
    String pluginId,
    String query,
  ) =>
      _invoke('searchPlugin', <String, Object?>{
        'pluginId': pluginId,
        'query': query,
      });

  Future<Map<String, dynamic>> loadMediaDetails(
    String pluginId,
    String itemUrl,
  ) =>
      _invoke('loadMediaDetails', <String, Object?>{
        'pluginId': pluginId,
        'itemUrl': itemUrl,
      });

  Future<Map<String, dynamic>> loadEpisodes(
    String pluginId,
    String itemUrl,
  ) =>
      _invoke('loadEpisodes', <String, Object?>{
        'pluginId': pluginId,
        'itemUrl': itemUrl,
      });

  Future<Map<String, dynamic>> resolvePlayback(
    String pluginId,
    String targetUrl, {
    bool isEpisode = false,
  }) =>
      _invoke('resolvePlayback', <String, Object?>{
        'pluginId': pluginId,
        'targetUrl': targetUrl,
        'isEpisode': isEpisode,
      });

  Future<Map<String, dynamic>> getSubtitles(
    String pluginId,
    String targetUrl,
  ) =>
      _invoke('getSubtitles', <String, Object?>{
        'pluginId': pluginId,
        'targetUrl': targetUrl,
      });

  Future<Map<String, dynamic>> setPluginRouting(
    String pluginId,
    List<String> sections,
  ) =>
      _invoke('setPluginRouting', <String, Object?>{
        'pluginId': pluginId,
        'sections': sections,
      });

  Future<Map<String, dynamic>> approveUnsignedPlugin(
    String pluginId, {
    required bool approved,
  }) =>
      _invoke('approveUnsignedPlugin', <String, Object?>{
        'pluginId': pluginId,
        'approved': approved,
      });

  Future<Map<String, dynamic>> _invoke(
    String method, [
    Map<String, Object?> arguments = const <String, Object?>{},
  ]) async {
    final requestId =
        '${DateTime.now().microsecondsSinceEpoch}-${++_sequence}';
    final response = await _methodChannel.invokeMapMethod<Object?, Object?>(
      method,
      <String, Object?>{
        ...arguments,
        'version': contractVersion,
        'requestId': requestId,
      },
    );

    if (response == null) {
      throw const Cs3BridgeException(
        'EMPTY_BRIDGE_RESPONSE',
        'The Android CS3 host returned no response.',
      );
    }
    if (response['version'] != contractVersion) {
      throw const Cs3BridgeException(
        'UNSUPPORTED_BRIDGE_VERSION',
        'The Android CS3 bridge version is not supported.',
      );
    }
    if (response['requestId'] != requestId) {
      throw const Cs3BridgeException(
        'REQUEST_ID_MISMATCH',
        'The Android CS3 host returned a response for another request.',
      );
    }
    if (response['ok'] != true) {
      throw Cs3BridgeException(
        (response['errorCode'] ?? 'CS3_ERROR').toString(),
        (response['message'] ?? 'The CS3 request failed.').toString(),
      );
    }

    final data = response['data'];
    if (data is! Map) {
      throw const Cs3BridgeException(
        'INVALID_BRIDGE_DATA',
        'The Android CS3 host returned an invalid data payload.',
      );
    }
    return Map<String, dynamic>.from(data);
  }
}
