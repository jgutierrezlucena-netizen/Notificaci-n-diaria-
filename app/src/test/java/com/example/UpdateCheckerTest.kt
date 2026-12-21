package com.example

import com.example.update.GitHubAsset
import com.example.update.GitHubRelease
import com.example.update.UpdateCheckResult
import com.example.update.UpdateChecker
import com.example.update.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `isNewerVersion ignores leading v and compares semantic versions`() {
        assertTrue(VersionComparator.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(VersionComparator.isNewerVersion("V1.1", "1.0"))
        assertTrue(VersionComparator.isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(VersionComparator.isNewerVersion("1.2", "1.0.5"))

        assertFalse(VersionComparator.isNewerVersion("v1.0", "1.0"))
        assertFalse(VersionComparator.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(VersionComparator.isNewerVersion("v0.9.9", "1.0"))
        assertFalse(VersionComparator.isNewerVersion("v1.0-beta", "1.0"))
    }

    @Test
    fun `evaluateRelease prefers apk asset browser_download_url`() {
        val release = GitHubRelease(
            tagName = "v1.2.0",
            htmlUrl = "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/tag/v1.2.0",
            assets = listOf(
                GitHubAsset(
                    name = "checksums.txt",
                    browserDownloadUrl = "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/download/v1.2.0/checksums.txt"
                ),
                GitHubAsset(
                    name = "PagoDiario-v1.2.0.apk",
                    browserDownloadUrl = "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/download/v1.2.0/PagoDiario-v1.2.0.apk"
                )
            )
        )

        val result = UpdateChecker.evaluateRelease(release, currentVersionName = "1.0")
        assertTrue(result is UpdateCheckResult.Available)
        val info = (result as UpdateCheckResult.Available).info
        assertTrue(info.isDirectApk)
        assertEquals(
            "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/download/v1.2.0/PagoDiario-v1.2.0.apk",
            info.downloadUrl
        )
    }

    @Test
    fun `evaluateRelease falls back to html_url when no apk asset exists`() {
        val release = GitHubRelease(
            tagName = "v1.2.0",
            htmlUrl = "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/tag/v1.2.0",
            assets = listOf(
                GitHubAsset(
                    name = "source.zip",
                    browserDownloadUrl = "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/download/v1.2.0/source.zip"
                )
            )
        )

        val result = UpdateChecker.evaluateRelease(release, currentVersionName = "1.0")
        assertTrue(result is UpdateCheckResult.Available)
        val info = (result as UpdateCheckResult.Available).info
        assertFalse(info.isDirectApk)
        assertEquals(
            "https://github.com/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/tag/v1.2.0",
            info.downloadUrl
        )
    }
}
