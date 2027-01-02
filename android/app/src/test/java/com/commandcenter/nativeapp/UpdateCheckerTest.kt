package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.update.parseLatestRelease
import com.commandcenter.nativeapp.feature.update.versionCodeOf
import com.commandcenter.nativeapp.feature.update.versionNameOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// فحص التحديث: بنقرا رد GitHub الحقيقي (قائمة الريليزات) ونطلع أحدث إصدار فيه APK.
class UpdateCheckerTest {

    private val releases = """
    [
      {"tag_name":"command-center-2.3.1","draft":false,"prerelease":false,"published_at":"2027-01-02T14:37:24Z",
       "body":"2.3.1 (versionCode 18)\n\nAPK SHA-256: 53fb...",
       "assets":[{"name":"command-center-2.3.1-vc18.apk","browser_download_url":"https://github.com/x/y/releases/download/command-center-2.3.1/command-center-2.3.1-vc18.apk","size":7601166}]},
      {"tag_name":"command-center-2.3.0","draft":false,"prerelease":false,"published_at":"2027-01-02T13:14:04Z",
       "body":"2.3.0 (versionCode 17)",
       "assets":[{"name":"command-center-2.3.0-vc17.apk","browser_download_url":"https://github.com/x/y/releases/download/command-center-2.3.0/command-center-2.3.0-vc17.apk","size":7601166}]},
      {"tag_name":"command-center-2.9.9","draft":true,"prerelease":false,"published_at":"",
       "body":"2.9.9 (versionCode 99)","assets":[{"name":"draft.apk","browser_download_url":"https://example.com/draft.apk"}]}
    ]
    """

    @Test
    fun versionCodeComesFromTheTagOrTheBody() {
        assertEquals(18, versionCodeOf("command-center-2.3.1", "2.3.1 (versionCode 18)"))
        assertEquals(19, versionCodeOf("command-center-2.3.2-vc19", ""))
        // التاج من غير vc والنص فيه versionCode
        assertEquals(19, versionCodeOf("command-center-2.3.2", "2.3.2 (versionCode 19)"))
        // تاج ونص من غير أي رقم
        assertEquals(0, versionCodeOf("command-center-2.3.2", ""))
    }

    @Test
    fun versionCodeFallsBackToTheApkName() {
        val json = """[{"tag_name":"command-center-2.3.2","draft":false,"published_at":"2027-01-02T14:37:24Z","body":"بدون رقم",
            "assets":[{"name":"command-center-2.3.2-vc19.apk","browser_download_url":"https://github.com/x/y/releases/download/t/a.apk"}]}]"""
        val info = parseLatestRelease(json, 18)
        assertEquals(19, info!!.versionCode)
    }

    @Test
    fun versionCodeFallsBackToTheBody() {
        assertEquals(17, versionCodeOf("release-jan", "الإصدار versionCode 17"))
        assertEquals(0, versionCodeOf("release-jan", "مفيش رقم"))
    }

    @Test
    fun versionNameIsReadable() {
        assertEquals("2.3.1", versionNameOf("command-center-2.3.1", ""))
        assertEquals("2.3.1", versionNameOf("", "2.3.1 (versionCode 18)"))
    }

    @Test
    fun newestPublishedReleaseWins() {
        val info = parseLatestRelease(releases, 17)
        assertEquals(18, info!!.versionCode)
        assertEquals("2.3.1", info.versionName)
        assertTrue(info.apkUrl.endsWith(".apk"))
        assertTrue(info.apkName.endsWith(".apk"))
    }

    @Test
    fun sameOrOlderVersionMeansNoUpdate() {
        assertNull(parseLatestRelease(releases, 18))
        assertNull(parseLatestRelease(releases, 19))
    }

    @Test
    fun draftsAreIgnored() {
        // 2.9.9 مسودة، فلازم تتجاهل حتى لو رقمها أكبر
        val info = parseLatestRelease(releases, 1)
        assertEquals(18, info!!.versionCode)
    }

    @Test
    fun releaseWithoutApkIsIgnored() {
        val json = """[{"tag_name":"command-center-3.0.0","draft":false,"published_at":"2027-01-03T00:00:00Z","body":"versionCode 30","assets":[]}]"""
        assertNull(parseLatestRelease(json, 1))
    }

    @Test
    fun brokenJsonIsSilent() {
        assertNull(parseLatestRelease("<>", 1))
    }
}
