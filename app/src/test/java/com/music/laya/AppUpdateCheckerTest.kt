package com.music.laya

import com.music.laya.data.AppUpdateChecker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class AppUpdateCheckerTest {
    private fun release(tag: String, asset: String, prerelease: Boolean = false) = Json.parseToJsonElement("""
        {"tag_name":"$tag","html_url":"https://github.com/04pril/Laya/releases/tag/$tag",
         "prerelease":$prerelease,"draft":false,"assets":[{"name":"$asset","state":"uploaded",
         "browser_download_url":"https://github.com/04pril/Laya/releases/download/$tag/$asset"}]}
    """).jsonObject

    @Test fun stableAndroidReleaseReplacesTheMatchingBeta() {
        val info = AppUpdateChecker.updateInfo(release("android-v1.9.7", "Laya-1.9.7-android-arm64-v8a.apk"),
            "1.9.7-beta.1", "android", listOf("arm64-v8a"))
        assertEquals("1.9.7", info?.version)
        assertTrue(info!!.apkUrl!!.endsWith("-android-arm64-v8a.apk"))
    }

    @Test fun iosOnlyReleaseDoesNotInterruptTheAndroidBeta() {
        assertNull(AppUpdateChecker.updateInfo(release("ios-v9.0.0", "Laya-9.0.0.ipa"),
            "1.9.7-beta.1", "android", listOf("arm64-v8a")))
    }

    @Test fun tvOrAnotherAbiIsNotOfferedToThePhone() {
        for (asset in listOf("Laya-2.0.0-android-tv-universal.apk", "Laya-2.0.0-android-x86_64.apk")) {
            assertNull(AppUpdateChecker.updateInfo(release("v2.0.0", asset),
                "1.9.7-beta.1", "android", listOf("arm64-v8a")))
        }
    }

    @Test fun prereleaseAndAlreadyInstalledVersionsAreNotStableUpdates() {
        assertNull(AppUpdateChecker.updateInfo(release("android-v2.0.0-beta.1", "Laya-2.0.0-android-universal.apk", true),
            "1.9.7-beta.1", "android", listOf("arm64-v8a")))
        assertNull(AppUpdateChecker.updateInfo(release("v1.9.7", "Laya-1.9.7-android-universal.apk"),
            "1.9.7", "android", listOf("arm64-v8a")))
    }
}
