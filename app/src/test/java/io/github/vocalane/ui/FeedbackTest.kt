package io.github.vocalane.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedbackTest {
    @Test
    fun linksAreEncoded() {
        val device = Feedback.device("samsung", "SM-S921B", "16")
        assertEquals("Samsung SM-S921B, Android 16", device)
        assertEquals(
            "https://github.com/Gioori/Vocalane/issues/new?template=feedback.yml&device=Samsung%20SM-S921B%2C%20Android%2016&version=0.1.1",
            Feedback.formUrl(device, "0.1.1")
        )
        assertEquals("mailto:vocalane@proton.me?subject=Vocalane%200.1.1&body=%0A%0AA%26B", Feedback.mailUrl("Vocalane 0.1.1", "\n\nA&B"))
    }

    /** The link fills in fields by their id: the form must have them. */
    @Test
    fun theFormHasTheFieldsWeFillIn() {
        val form = File("../.github/ISSUE_TEMPLATE/feedback.yml").readText()
        assertTrue(form.contains("id: device") && form.contains("id: version"))
    }
}
