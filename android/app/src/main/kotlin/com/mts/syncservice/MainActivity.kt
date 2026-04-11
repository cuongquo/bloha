package com.mts.syncservice

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        GatewayMethodChannel(this, flutterEngine.dartExecutor.binaryMessenger)
            .register()
    }
}
