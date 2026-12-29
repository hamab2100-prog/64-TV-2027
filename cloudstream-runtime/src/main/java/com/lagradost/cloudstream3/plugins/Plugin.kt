package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * Aligned with official CloudStream v4.9.1:
 * app/src/main/java/com/lagradost/cloudstream3/plugins/Plugin.kt
 *
 * VideoClickAction is intentionally omitted in this isolated PoC as it belongs
 * to CloudStream's own UI layer, which 64 TV does not adopt.
 */
abstract class Plugin : BasePlugin() {
    @Throws(Throwable::class)
    open fun load(context: Context) {
        load()
    }

    var resources: Resources? = null
    var openSettings: ((context: Context) -> Unit)? = null
}
