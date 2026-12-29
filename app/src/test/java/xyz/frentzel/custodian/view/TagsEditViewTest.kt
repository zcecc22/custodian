package xyz.frentzel.custodian.view

import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.R
import xyz.frentzel.custodian.database.element.Tags
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagsEditViewTest {

    private val view = TagsEditView(ContextThemeWrapper(
        ApplicationProvider.getApplicationContext(), R.style.Theme_Material3_Dark
    ))

    @Test
    fun tagsAreText() {
        view.tags = Tags("work,home page")
        assertEquals("work, home page", view.text.toString())
        view.setText("work, home page; bank , ,work")
        assertEquals(listOf("work", "home page", "bank"), view.tags.toStringList())
    }

    @Test
    fun addAndRemove() {
        view.addTag("OTP")
        view.addTag("work")
        view.addTag("OTP")
        assertEquals(listOf("OTP", "work"), view.tags.toStringList())
        view.removeTag("OTP")
        view.removeTag("unknown")
        assertEquals("work", view.text.toString())
        view.removeTag("work")
        assertEquals("", view.text.toString())
    }
}
