package com.mts.syncservice

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

private const val CHANNEL = "com.mts.syncservice/vpn"
private const val EVENT_CHANNEL = "com.mts.syncservice/vpn_events"
private const val VPN_PERMISSION_REQUEST = 1001

/**
 * Bridge between Flutter and native Android VPN code.
 * Handles MethodChannel for start/stop/status, EventChannel for state updates.
 * Also manages the Android VPN permission flow (VpnService.prepare).
 */
class GatewayMethodChannel(
    private val activity: Activity,
    messenger: BinaryMessenger
) : MethodChannel.MethodCallHandler {

    private val channel = MethodChannel(messenger, CHANNEL)
    private val eventChannel = EventChannel(messenger, EVENT_CHANNEL)
    private var pendingResult: MethodChannel.Result? = null
    private var eventSink: EventChannel.EventSink? = null

    fun register() {
        channel.setMethodCallHandler(this)
        eventChannel.setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(args: Any?, sink: EventChannel.EventSink) {
                eventSink = sink
                TunnelManager.getInstance(activity).eventSink = sink
            }

            override fun onCancel(args: Any?) {
                eventSink = null
            }
        })
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "start" -> handleStart(call, result)
            "stop" -> handleStop(result)
            "status" -> handleStatus(result)
            "updateConfig" -> handleUpdateConfig(call, result)
            else -> result.notImplemented()
        }
    }

    private fun handleStart(call: MethodCall, result: MethodChannel.Result) {
        @Suppress("UNCHECKED_CAST")
        val config = call.argument<Map<String, String>>("config")
            ?: return result.error("INVALID_ARG", "config required", null)

        pendingResult = result

        // Check if VPN permission is needed
        val intent = VpnService.prepare(activity)
        if (intent != null) {
            // Permission dialog will be shown
            TunnelManager.getInstance(activity).pendingConfig = config
            activity.startActivityForResult(intent, VPN_PERMISSION_REQUEST)
        } else {
            // Permission already granted
            TunnelManager.getInstance(activity).start(config, result)
        }
    }

    private fun handleStop(result: MethodChannel.Result) {
        TunnelManager.getInstance(activity).stop(result)
    }

    private fun handleStatus(result: MethodChannel.Result) {
        val status = TunnelManager.getInstance(activity).statusMap()
        result.success(status)
    }

    private fun handleUpdateConfig(call: MethodCall, result: MethodChannel.Result) {
        @Suppress("UNCHECKED_CAST")
        val config = call.argument<Map<String, String>>("config")
            ?: return result.error("INVALID_ARG", "config required", null)

        TunnelManager.getInstance(activity).updateConfig(config, result)
    }

    /**
     * Called by MainActivity when VPN permission result arrives.
     * onActivityResult from the parent activity routes here.
     */
    fun onVpnPermissionResult(resultCode: Int) {
        val mgr = TunnelManager.getInstance(activity)
        if (resultCode == Activity.RESULT_OK) {
            // Permission granted, proceed with tunnel start
            mgr.start(mgr.pendingConfig ?: emptyMap(), pendingResult)
        } else {
            // Permission denied
            pendingResult?.error("PERMISSION_DENIED", "VPN permission denied by user", null)
        }
        pendingResult = null
    }
}
