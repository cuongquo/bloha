import 'package:flutter/material.dart';
import 'vpn_channel.dart';

void main() {
  runApp(const MtsSyncApp());
}

class MtsSyncApp extends StatelessWidget {
  const MtsSyncApp({Key? key}) : super(key: key);

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'MTS Sync',
      theme: ThemeData(
        primarySwatch: Colors.blue,
        useMaterial3: true,
      ),
      home: const HomeScreen(),
    );
  }
}

class HomeScreen extends StatefulWidget {
  const HomeScreen({Key? key}) : super(key: key);

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  bool _isConnected = false;
  String _status = 'Disconnected';
  late String _vpnState;

  final _serverController = TextEditingController(
    text: 'your-vpn-server.com:51820',
  );
  final _privateKeyController = TextEditingController();
  final _publicKeyController = TextEditingController();

  @override
  void initState() {
    super.initState();
    _checkStatus();
    _listenToStateChanges();
  }

  @override
  void dispose() {
    _serverController.dispose();
    _privateKeyController.dispose();
    _publicKeyController.dispose();
    super.dispose();
  }

  void _checkStatus() async {
    try {
      final status = await VpnChannel.status();
      setState(() {
        _isConnected = status['running'] as bool? ?? false;
        _status = _isConnected ? 'Connected' : 'Disconnected';
      });
    } catch (e) {
      print('Error checking status: $e');
    }
  }

  void _listenToStateChanges() {
    VpnChannel.stateStream.listen(
      (event) {
        setState(() {
          _vpnState = event['state'] as String? ?? 'UNKNOWN';
          if (_vpnState == 'UP') {
            _status = 'Connected';
            _isConnected = true;
          } else if (_vpnState == 'DOWN') {
            _status = 'Disconnected';
            _isConnected = false;
          }
        });
      },
      onError: (error) {
        print('VPN state stream error: $error');
      },
    );
  }

  Future<void> _toggleVpn() async {
    if (_isConnected) {
      await _disconnect();
    } else {
      await _connect();
    }
  }

  Future<void> _connect() async {
    if (_privateKeyController.text.isEmpty ||
        _publicKeyController.text.isEmpty ||
        _serverController.text.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Please fill all fields')),
      );
      return;
    }

    try {
      setState(() => _status = 'Connecting...');

      final config = {
        'privateKey': _privateKeyController.text.trim(),
        'peerPublicKey': _publicKeyController.text.trim(),
        'endpoint': _serverController.text.trim(),
        'jc': '4',
        'jMin': '40',
        'jMax': '70',
      };

      await VpnChannel.start(config);

      setState(() {
        _isConnected = true;
        _status = 'Connected';
      });
    } catch (e) {
      setState(() => _status = 'Error: $e');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Connection failed: $e')),
      );
    }
  }

  Future<void> _disconnect() async {
    try {
      setState(() => _status = 'Disconnecting...');
      await VpnChannel.stop();
      setState(() {
        _isConnected = false;
        _status = 'Disconnected';
      });
    } catch (e) {
      setState(() => _status = 'Error: $e');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Disconnection failed: $e')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('MTS Sync'),
        centerTitle: true,
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // Status display
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  children: [
                    Text(
                      _status,
                      style: Theme.of(context).textTheme.headlineSmall,
                    ),
                    const SizedBox(height: 8),
                    Container(
                      width: 80,
                      height: 80,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color:
                            _isConnected ? Colors.green : Colors.grey.shade400,
                      ),
                      child: Icon(
                        _isConnected ? Icons.check : Icons.close,
                        color: Colors.white,
                        size: 40,
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 24),

            // Configuration inputs
            TextField(
              controller: _serverController,
              decoration: const InputDecoration(
                labelText: 'VPN Server',
                hintText: 'server.com:51820',
                border: OutlineInputBorder(),
              ),
              enabled: !_isConnected,
            ),
            const SizedBox(height: 16),

            TextField(
              controller: _privateKeyController,
              decoration: const InputDecoration(
                labelText: 'Private Key',
                hintText: 'Base64 encoded...',
                border: OutlineInputBorder(),
              ),
              maxLines: 3,
              enabled: !_isConnected,
            ),
            const SizedBox(height: 16),

            TextField(
              controller: _publicKeyController,
              decoration: const InputDecoration(
                labelText: 'Server Public Key',
                hintText: 'Base64 encoded...',
                border: OutlineInputBorder(),
              ),
              maxLines: 3,
              enabled: !_isConnected,
            ),
            const SizedBox(height: 24),

            // Connect/Disconnect button
            ElevatedButton(
              onPressed: _toggleVpn,
              style: ElevatedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 16),
                backgroundColor: _isConnected ? Colors.red : Colors.green,
              ),
              child: Text(
                _isConnected ? 'Disconnect' : 'Connect',
                style: const TextStyle(fontSize: 16, color: Colors.white),
              ),
            ),
            const SizedBox(height: 24),

            // Info
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.blue.shade50,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'How to get keys:',
                    style: TextStyle(fontWeight: FontWeight.bold),
                  ),
                  const SizedBox(height: 8),
                  const Text(
                    '1. Set up AmneziaWG 2.0 on your VPS\n'
                    '2. Generate client keys using wg-quick or amnesiawg-tools\n'
                    '3. Paste the Base64-encoded keys above\n'
                    '4. Server address: your-vps-ip:port',
                    style: TextStyle(fontSize: 12),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Status: $_status',
                    style: const TextStyle(fontSize: 12, color: Colors.grey),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
