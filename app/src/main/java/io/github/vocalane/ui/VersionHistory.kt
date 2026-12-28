package io.github.vocalane.ui

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import io.github.vocalane.R

/** One released version; the lists are string arrays in versions.xml, 0 when there is nothing to say. */
internal data class Release(
    val version: String,
    /** ISO date. */
    val date: String,
    @StringRes val summary: Int,
    @ArrayRes val news: Int = 0,
    @ArrayRes val fixes: Int = 0
)

/** Newest first. The first one must match versionName in build.gradle.kts (checked by a unit test). */
internal object VersionHistory {
    val releases = listOf(
        Release("0.1.1", "2026-12-28", R.string.v011_summary, news = R.array.v011_new),
        Release("0.1.0", "2026-12-28", R.string.v010_summary, news = R.array.v010_new)
    )
}
