package com.calmotter.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
class ClockTimeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = TimeZone.getDefault()

    @After fun restoreZone() = TimeZone.setDefault(zone)

    /** Gli spazi stretti che certe versioni di ICU mettono prima di AM/PM. */
    private fun String.plain() = replace('\u202f', ' ').replace('\u00a0', ' ')

    @Test
    fun followsThePhoneSettingNotTheLanguage() {
        useClock(context, 24)
        assertEquals("21:00", clockTime(context, 21 * 60))
        assertEquals("07:05", clockTime(context, 7 * 60 + 5))
        useClock(context, 12)
        assertEquals("9:00 PM", clockTime(context, 21 * 60).plain())
        assertEquals("12:00 AM", clockTime(context, 0).plain())
    }

    @Test
    fun anInstantAndASetTimeReadTheSame() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"))
        useClock(context, 24)
        // 28 marzo 2027: alle 2:00 l'ora passa alle 3:00.
        val at = LocalDateTime.of(2027, 3, 28, 21, 30).atZone(ZoneId.of("Europe/Rome")).toInstant().toEpochMilli()
        assertEquals(clockTime(context, 21 * 60 + 30), clockTime(context, at))
    }
}
