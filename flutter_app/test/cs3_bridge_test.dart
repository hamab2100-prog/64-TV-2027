import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sixty_four_tv/core/platform/cs3_bridge.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel('test.64tv/cs3');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  tearDown(() {
    messenger.setMockMethodCallHandler(channel, null);
  });

  test('sends versioned requests and returns the matching data envelope',
      () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      final arguments =
          Map<Object?, Object?>.from(call.arguments as Map<Object?, Object?>);
      expect(call.method, 'addPluginFromUrl');
      expect(arguments['url'], 'https://example.org/plugins.json');
      expect(arguments['version'], Cs3Bridge.contractVersion);
      expect(arguments['requestId'], isA<String>());

      return <String, Object?>{
        'version': Cs3Bridge.contractVersion,
        'requestId': arguments['requestId'],
        'ok': true,
        'data': <String, Object?>{'status': 'accepted'},
      };
    });

    final bridge = Cs3Bridge(methodChannel: channel);
    expect(
      await bridge.addPluginFromUrl('https://example.org/plugins.json'),
      <String, dynamic>{'status': 'accepted'},
    );
  });

  test('rejects responses from an unsupported contract version', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      final arguments =
          Map<Object?, Object?>.from(call.arguments as Map<Object?, Object?>);
      return <String, Object?>{
        'version': Cs3Bridge.contractVersion + 1,
        'requestId': arguments['requestId'],
        'ok': true,
        'data': <String, Object?>{},
      };
    });

    final bridge = Cs3Bridge(methodChannel: channel);
    await expectLater(
      bridge.getRuntimeStatus(),
      throwsA(
        isA<Cs3BridgeException>().having(
          (error) => error.code,
          'code',
          'UNSUPPORTED_BRIDGE_VERSION',
        ),
      ),
    );
  });

  test('maps native error envelopes to a typed bridge exception', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      final arguments =
          Map<Object?, Object?>.from(call.arguments as Map<Object?, Object?>);
      return <String, Object?>{
        'version': Cs3Bridge.contractVersion,
        'requestId': arguments['requestId'],
        'ok': false,
        'errorCode': 'PLUGIN_NOT_FOUND',
        'message': 'The requested plugin is not installed.',
      };
    });

    final bridge = Cs3Bridge(methodChannel: channel);
    await expectLater(
      bridge.removePlugin('missing-plugin'),
      throwsA(
        isA<Cs3BridgeException>()
            .having((error) => error.code, 'code', 'PLUGIN_NOT_FOUND')
            .having(
              (error) => error.message,
              'message',
              'The requested plugin is not installed.',
            ),
      ),
    );
  });
}
