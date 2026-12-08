package com.calmotter.app

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {

    private fun layout(w: Int, h: Int) = widgetLayoutFor(DpSize(w.dp, h.dp))

    @Test
    fun everySizeHasALayout() {
        assertEquals(WidgetLayout.COMPACT, layout(40, 40))
        assertEquals(WidgetLayout.COMPACT, layout(57, 200))
        assertEquals(WidgetLayout.PILL, layout(130, 57))
        assertEquals(WidgetLayout.DURATIONS, layout(270, 57))
        assertEquals(WidgetLayout.DURATIONS, layout(400, 80))
        assertEquals(WidgetLayout.TALL, layout(130, 130))
        assertEquals(WidgetLayout.FULL, layout(270, 130))
        assertEquals(WidgetLayout.FULL, layout(400, 400))
    }

    @Test
    fun widgetDurationsAreOfferedByTheApp() {
        assertTrue(WIDGET_DURATIONS.all { it in SESSION_DURATION_OPTIONS })
        assertEquals(3, WIDGET_DURATIONS.size)
    }
}
