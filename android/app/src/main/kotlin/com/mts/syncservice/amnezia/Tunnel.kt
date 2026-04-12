package com.mts.syncservice.amnezia

// Stub for Tunnel - real implementation would come from amneziawg-android
data class Tunnel(
    val name: String = "default"
) {
    enum class State {
        UP, DOWN, TOGGLING_UP, TOGGLING_DOWN
    }
}
