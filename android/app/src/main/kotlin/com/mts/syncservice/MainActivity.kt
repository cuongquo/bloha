package com.mts.syncservice

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    private lateinit var methodChannel: GatewayMethodChannel

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        methodChannel = GatewayMethodChannel(this, flutterEngine.dartExecutor.binaryMessenger)
        methodChannel.register()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001) {  // VPN_PERMISSION_REQUEST
            methodChannel.onVpnPermissionResult(resultCode)
        }
    }
}
