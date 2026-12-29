package com.nexora.devicebridge

/**
 * Native Cloudflare Quick Tunnel bridge.
 *
 * The native library is packaged by the Android CI build for each supported ABI.
 */
internal object CloudflareTunnel {
    init {
        System.loadLibrary("dl_cloudflare_quick_tunnel")
        System.loadLibrary("qttunnel_jni")
    }

    external fun start(port: Int): Long
    external fun url(context: Long): String?
    external fun stop(context: Long)
}
