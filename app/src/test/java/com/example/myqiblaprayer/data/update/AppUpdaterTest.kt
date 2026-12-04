package com.example.myqiblaprayer.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun newerPatchIsAnUpdate() {
        assertTrue(isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("1.2", "1.1.9"))
    }

    @Test
    fun sameOrOlderVersionIsNotAnUpdate() {
        assertFalse(isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("1.0", "1.0.0"))
        assertFalse(isNewerVersion("1.0.0", "1.0.1"))
    }

    @Test
    fun releaseWithNewerApkIsAvailable() {
        val result = interpretRelease(
            GithubRelease(
                tagName = "v1.0.1",
                body = "Fixes the compass.",
                assets = listOf(
                    GithubAsset("source.zip", "https://example.com/source.zip"),
                    GithubAsset("app.apk", "https://example.com/app.apk"),
                    GithubAsset("other.apk", "https://example.com/other.apk"),
                ),
            ),
            currentVersion = "1.0.0",
        )
        assertEquals(
            UpdateCheckResult.UpdateAvailable(
                version = "1.0.1",
                notes = "Fixes the compass.",
                downloadUrl = "https://example.com/app.apk",
            ),
            result,
        )
    }

    @Test
    fun newerReleaseWithoutAnApkIsUpToDate() {
        val result = interpretRelease(
            GithubRelease(
                tagName = "v1.0.1",
                body = "No binary",
                assets = listOf(GithubAsset("notes.txt", "https://example.com/notes.txt")),
            ),
            currentVersion = "1.0.0",
        )
        assertEquals(UpdateCheckResult.UpToDate, result)
    }

    @Test
    fun currentReleaseIsUpToDate() {
        val result = interpretRelease(
            GithubRelease(
                tagName = "1.0.0",
                body = "Current",
                assets = listOf(GithubAsset("app.apk", "https://example.com/app.apk")),
            ),
            currentVersion = "1.0.0",
        )
        assertEquals(UpdateCheckResult.UpToDate, result)
    }
}
