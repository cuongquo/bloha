package com.mts.syncservice.amnezia

// Stub for GoBackend - real implementation would come from amneziawg-android
object GoBackend {
    fun setState(tunnel: Tunnel, state: Tunnel.State): Boolean = false
    fun getState(tunnel: Tunnel): Tunnel.State = Tunnel.State.DOWN
}
