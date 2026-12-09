package com.rasid.balances.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun compareVersions_handlesMultiDigitSegmentsAndPrefixes() {
        assertTrue(AppUpdater.compareVersions("v1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdater.compareVersions("v1.10.0", "1.2.9") > 0)
        assertEquals(0, AppUpdater.compareVersions("v1.2", "1.2.0"))
        assertTrue(AppUpdater.compareVersions("1.0.0", "1.0.1") < 0)
        assertTrue(AppUpdater.isUpdateNewer("1.0.1", null, "1.0.0", 1))
        assertTrue(AppUpdater.isUpdateNewer("1.0.0", 2, "1.0.0", 1))
        assertFalse(AppUpdater.isUpdateNewer("1.0.1", 1, "1.0.0", 2))
    }

    @Test
    fun parseGitHubReleaseJson_extractsApkDigestAndVersionCode() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0+3",
              "name": "الإصدار 1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "تحسينات الاستيراد\n[mandatory]",
              "published_at": "2026-12-08T12:00:00Z",
              "html_url": "https://github.com/Abdrabboa/CustomerBalances/releases/tag/v1.1.0",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "size": 9000000,
                  "browser_download_url": "https://github.com/Abdrabboa/CustomerBalances/releases/download/v1.1.0/app-debug.apk"
                },
                {
                  "name": "Hawel-v1.1.0-release.apk",
                  "size": 12456789,
                  "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                  "browser_download_url": "https://github.com/Abdrabboa/CustomerBalances/releases/download/v1.1.0/Hawel-v1.1.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdater.parseGitHubReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("1.1.0", parsed!!.versionName)
        assertEquals(3, parsed.versionCode)
        assertEquals("Hawel-v1.1.0-release.apk", parsed.apkFileName)
        assertEquals(12456789L, parsed.sizeBytes)
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            parsed.sha256,
        )
        assertTrue(parsed.mandatory)
        assertTrue(parsed.changelog.contains("تحسينات الاستيراد"))
    }

    @Test
    fun parseGitHubReleaseJson_ignoresDraftsAndNullBodyGracefully() {
        val draftJson = """{"tag_name":"v2.0.0","draft":true,"assets":[]}"""
        assertNull(AppUpdater.parseGitHubReleaseJson(draftJson))

        val nullBodyJson = """
            {
              "tag_name": "v1.0.2",
              "draft": false,
              "prerelease": false,
              "body": null,
              "assets": [
                {
                  "name": "Hawel.apk",
                  "size": 8000000,
                  "digest": null,
                  "browser_download_url": "https://github.com/Abdrabboa/CustomerBalances/releases/download/v1.0.2/Hawel.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdater.parseGitHubReleaseJson(nullBodyJson)
        assertNotNull(parsed)
        assertEquals("1.0.2", parsed!!.versionName)
        assertNull(parsed.sha256)
        assertFalse(parsed.changelog.equals("null", ignoreCase = true))
    }

    @Test
    fun parseCustomUpdateJson_rejectsInsecureHttpUrls() {
        val insecure = """
            {
              "versionName": "1.2.0",
              "versionCode": 4,
              "apkUrl": "http://example.com/app.apk"
            }
        """.trimIndent()
        assertNull(AppUpdater.parseCustomUpdateJson(insecure))

        val valid = """
            {
              "versionName": "1.2.0",
              "versionCode": 4,
              "apkUrl": "https://github.com/Abdrabboa/CustomerBalances/releases/download/v1.2.0/app-release.apk",
              "sizeBytes": 10485760,
              "changelog": "تحديث مهم"
            }
        """.trimIndent()
        val parsed = AppUpdater.parseCustomUpdateJson(valid)
        assertNotNull(parsed)
        assertEquals("1.2.0", parsed!!.versionName)
        assertEquals(4, parsed.versionCode)
        assertEquals(10485760L, parsed.sizeBytes)
    }
}
