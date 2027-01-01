package com.example

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.LinearLayout
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Media3NativeControlsLayoutTest {

    @Test
    fun playerViewInflatesWithAppCompatThemeAndContainsNativeBottomControlsRow() {
        val applicationContext = ApplicationProvider.getApplicationContext<Context>()
        val themedContext = ContextThemeWrapper(applicationContext, R.style.Theme_MyApplication)

        val playerView = PlayerView(themedContext)
        val controlsId = themedContext.resources.getIdentifier(
            "exo_basic_controls",
            "id",
            "androidx.media3.ui"
        )

        assertTrue("Media3 native controls row resource must exist", controlsId != 0)
        assertNotNull(
            "Media3 native bottom controls row must be a LinearLayout",
            playerView.findViewById<LinearLayout>(controlsId)
        )
    }
}
