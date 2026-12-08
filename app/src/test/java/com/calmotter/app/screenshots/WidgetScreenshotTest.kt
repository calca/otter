package com.calmotter.app.screenshots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import com.calmotter.app.AppTheme
import com.calmotter.app.LastDuration
import com.calmotter.app.PauseGlanceWidget
import com.calmotter.app.SessionManager
import com.calmotter.app.ThemeManager
import com.calmotter.app.installFakeAndroidKeyStore
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Il widget a ogni taglia: Glance lo compone in RemoteViews, che qui si
 * applicano a una View vera e si disegnano. Le misure sono quelle di un
 * launcher tipico (circa 70dp per cella meno i margini).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "hdpi")
class WidgetScreenshotTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        installFakeAndroidKeyStore()
        LastDuration.save(context, 30)
    }

    private fun shoot(name: String, w: Int, h: Int) {
        val size = DpSize(w.dp, h.dp)
        val views = runBlocking { PauseGlanceWidget().compose(context, size = size) }
        val density = context.resources.displayMetrics.density
        val pw = (w * density).toInt()
        val ph = (h * density).toInt()
        val parent = FrameLayout(context)
        val view = views.apply(context, parent)
        parent.addView(view, FrameLayout.LayoutParams(pw, ph))
        parent.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY),
        )
        parent.layout(0, 0, pw, ph)
        val bitmap = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        // Un fondo da launcher, per vedere gli angoli arrotondati.
        bitmap.eraseColor(0xFF7A8C99.toInt())
        parent.draw(Canvas(bitmap))
        Screenshots.assertMatches(bitmap, "widget-$name")
    }

    @Test fun size1x1() = shoot("1x1", 57, 57)
    @Test fun size2x1() = shoot("2x1", 130, 57)
    @Test fun size4x1() = shoot("4x1", 270, 57)
    @Test fun size2x2() = shoot("2x2", 130, 130)
    @Test fun size4x2() = shoot("4x2", 270, 130)
    @Test fun size4x3() = shoot("4x3", 270, 200)

    @Test
    @Config(qualifiers = "night-hdpi")
    fun size4x2Dark() = shoot("4x2-dark", 270, 130)

    @Test
    fun size4x1DawnClay() {
        ThemeManager.setTheme(context, AppTheme.DAWN_CLAY)
        shoot("4x1-dawn-clay", 270, 57)
    }

    @Test
    fun activeSizes() {
        SessionManager.getInstance(context).startSession(30)
        shoot("active-4x1", 270, 57)
        shoot("active-2x2", 130, 130)
    }
}
