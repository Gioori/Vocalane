package io.github.vocalane.ui

import io.github.vocalane.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class VersionHistoryTest {
    @Test
    fun `the installed version is the newest one listed`() {
        assertEquals(BuildConfig.VERSION_NAME, VersionHistory.releases.first().version)
    }

    @Test
    fun `newest first, each version once`() {
        val releases = VersionHistory.releases
        assertEquals(releases.size, releases.distinctBy { it.version }.size)
        assertEquals(releases, releases.sortedByDescending { LocalDate.parse(it.date) })
    }
}
