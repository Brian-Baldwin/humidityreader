package com.example.humidityreader

import android.Manifest
import android.view.View
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @Test
    fun launch_showsCameraPreview() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(
            instrumentation.targetContext.packageName,
            Manifest.permission.CAMERA
        )

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                fun isVisible(id: Int) = activity.findViewById<View>(id).isVisible

                assertTrue(isVisible(R.id.viewFinder))
                assertTrue(isVisible(R.id.image_capture_button))
                assertFalse(isVisible(R.id.iv_capture))
                assertFalse(isVisible(R.id.result_text))
                assertFalse(isVisible(R.id.ib_close))
            }
        }
    }
}
