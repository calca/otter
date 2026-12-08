package com.calmotter.app

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {

    private fun spec(w: Int, h: Int) = widgetSpecFor(DpSize(w.dp, h.dp))

    @Test
    fun pebblesFollowTheRoom() {
        assertEquals(0, spec(57, 57).pebbles)      // 1×1: solo lo stagno
        assertEquals(1, spec(130, 57).pebbles)     // 2×1: l'ultima durata
        assertEquals(3, spec(270, 57).pebbles)     // 4×1: le tre durate
        assertEquals(3, spec(130, 130).pebbles)    // 2×2: sotto lo stagno
        assertEquals(3, spec(270, 130).pebbles)
        assertEquals(3, spec(270, 200).pebbles)
        assertEquals(false, spec(270, 57).vertical)
        assertEquals(true, spec(130, 130).vertical)
    }

    @Test
    fun everythingFitsTheWidget() {
        for (w in 40..500 step 10) for (h in 40..500 step 10) {
            val s = spec(w, h)
            val pebblesW = if (s.pebbles == 0) 0f else s.pebbles * s.pebble + (s.pebbles - 1) * 6f
            val totalW = if (s.vertical) maxOf(s.pond, pebblesW) else s.pond + (if (s.pebbles > 0) 8f + pebblesW else 0f)
            val totalH = if (s.vertical) s.pond + (if (s.pebbles > 0) 8f + s.pebble else 0f) else maxOf(s.pond, s.pebble)
            assertTrue("$w×$h: $s", totalW <= w && totalH <= h && s.pond >= 30f)
            assertTrue("$w×$h: sassi piccoli", s.pebbles == 0 || s.pebble >= 34f)
        }
    }

    @Test
    fun widgetDurationsAreOfferedByTheApp() {
        assertTrue(WIDGET_DURATIONS.all { it in SESSION_DURATION_OPTIONS })
        assertEquals(3, WIDGET_DURATIONS.size)
    }
}
