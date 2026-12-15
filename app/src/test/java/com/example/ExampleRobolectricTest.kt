package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.boost.DeviceOptimizerEngine
import com.example.model.ThermalLevel
import com.example.recorder.formatElapsedTime
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("No1 Recorder", appName)
    }

    @Test
    fun `format elapsed time formats mm ss and hh mm ss`() {
        assertEquals("00:00", formatElapsedTime(0L))
        assertEquals("01:05", formatElapsedTime(65_000L))
        assertEquals("01:02:03", formatElapsedTime(3_723_000L))
    }

    @Test
    fun `thermal level resolves accurately across temperatures`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = DeviceOptimizerEngine(context)
        assertEquals(ThermalLevel.COOL, engine.resolveThermalLevel(33.5f, 0))
        assertEquals(ThermalLevel.OPTIMAL, engine.resolveThermalLevel(38.0f, 0))
        assertEquals(ThermalLevel.WARM, engine.resolveThermalLevel(40.5f, 0))
        assertEquals(ThermalLevel.HOT, engine.resolveThermalLevel(43.5f, 0))
    }
}
