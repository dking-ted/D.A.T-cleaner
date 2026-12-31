package com.dat.cleaner.cleaning

import kotlin.system.exitProcess

/** Runs in a separate process started by Shizuku, with the same rights as ADB. */
class CacheService : ICacheService.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    /**
     * Asks Android to make about 1 TB usable. No phone can, so it deletes every
     * app cache it is able to. The exit code says nothing about how much was freed.
     */
    override fun trimCaches(): Int =
        Runtime.getRuntime().exec(arrayOf("pm", "trim-caches", "999999999999")).waitFor()
}
