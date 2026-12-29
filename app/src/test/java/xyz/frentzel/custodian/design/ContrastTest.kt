package xyz.frentzel.custodian.design

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.R

/** WCAG 2 contrast of the theme's roles. 4.5:1 is the bar for normal text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContrastTest {

    private val context: Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_Custodian)

    private fun color(@AttrRes role: Int): Int {
        val value = TypedValue()
        assertTrue(context.theme.resolveAttribute(role, value, true))
        return if (value.resourceId != 0) context.getColor(value.resourceId) else value.data
    }

    private fun assertReads(what: String, @AttrRes text: Int, @AttrRes ground: Int) {
        assertEquals("$what: the ground is opaque", 255, Color.alpha(color(ground)))
        val ratio = ColorUtils.calculateContrast(color(text), color(ground))
        assertTrue("$what is %.2f:1, needs 4.5:1".format(ratio), ratio >= 4.5)
    }

    @Test
    fun `the accent reads on the background, cards and dialogs`() {
        assertReads("accent on the background", R.attr.colorPrimary, R.attr.colorSurface)
        assertReads("accent on cards", R.attr.colorPrimary, R.attr.colorSurfaceContainer)
        assertReads("accent on dialogs", R.attr.colorPrimary, R.attr.dialogBackgroundColor)
        assertReads("secondary on the background", R.attr.colorSecondary, R.attr.colorSurface)
    }

    @Test
    fun `text reads on filled buttons and selected rows`() {
        assertReads("text on the accent", R.attr.colorOnPrimary, R.attr.colorPrimary)
        assertReads("text on a selected row", R.attr.colorOnSecondary, R.attr.colorSecondary)
    }

    @Test
    fun `body text reads on the background, cards and dialogs`() {
        for (text in listOf(R.attr.colorOnSurface, android.R.attr.textColorPrimary, android.R.attr.textColorSecondary)) {
            assertReads("text on the background", text, R.attr.colorSurface)
            assertReads("text on cards", text, R.attr.colorSurfaceContainer)
            assertReads("text on dialogs", text, R.attr.dialogBackgroundColor)
        }
    }
}
