package com.lagradost.cloudstream3

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import java.nio.charset.Charset

/**
 * 64 TV host-side binary compatibility bridge for CloudStream v4.9.1 plugins.
 *
 * The application entry Activity subclasses this class so DEX references to
 * com.lagradost.cloudstream3.MainActivity resolve to the real 64 TV Activity,
 * rather than a detached placeholder Activity.
 *
 * This is deliberately a compatibility surface, not a copy of CloudStream UI.
 * APIs not implemented here must be added only when verified from plugin DEX
 * references and backed by equivalent 64 TV behavior.
 */
open class MainActivity : AppCompatActivity() {
    companion object {
        @JvmField
        var activity: MainActivity? = null

        @JvmField
        var lastError: String? = null

        const val TAG: String = "MAINACT"
        const val ANIMATED_OUTLINE: Boolean = false
        const val API_NAME_EXTRA_KEY: String = "API_NAME_EXTRA_KEY"

        @JvmStatic
        fun setLastError(context: Context) {
            if (lastError != null) return
            val errorFile = context.filesDir.resolve("last_error")
            if (errorFile.exists() && errorFile.isFile) {
                lastError = errorFile.readText(Charset.defaultCharset())
                errorFile.delete()
            } else {
                lastError = null
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activity = this
    }

    override fun onDestroy() {
        if (activity === this) activity = null
        super.onDestroy()
    }
}
