package com.mts.syncservice

import android.app.Activity
import android.util.Log
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class GatewayMethodChannel(
    private val activity: Activity,
    messenger: BinaryMessenger
) {
    private val methodChannel = MethodChannel(messenger, "com.mts.syncservice/vpn")
    private val eventChannel = EventChannel(messenger, "com.mts.syncservice/vpn_events")

    fun register() {
        methodChannel.setMethodCallHandler { call, result ->
            when (call.method) {
                "start" -> {
                    Log.i("VMC", "start()")
                    result.success(mapOf("status" to "started"))
                }
                "stop" -> {
                    Log.i("VMC", "stop()")
                    result.success(mapOf("status" to "stopped"))
                }
                "status" -> {
                    result.success(mapOf("running" to false))
                }
                else -> result.notImplemented()
            }
        }

        eventChannel.setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(args: Any?, events: EventChannel.EventSink?) {
                Log.i("VMC", "Stream started")
                events?.success(mapOf("state" to "DOWN"))
            }

            override fun onCancel(args: Any?) {
                Log.i("VMC", "Stream ended")
            }
        })
    }

    fun onVpnPermissionResult(code: Int) {
        Log.i("VMC", "VPN permission: $code")
    }
}
