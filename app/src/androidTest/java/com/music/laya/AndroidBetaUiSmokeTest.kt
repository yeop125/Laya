package com.music.laya

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.laya.data.settings.AppSettings
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt in on a test emulator with -e layaUiFixture true. Uses a signed-out local fixture. */
@RunWith(AndroidJUnit4::class)
class AndroidBetaUiSmokeTest {
    @Test fun homeSettingsBackAndSearchStayAliveWithGlassEnabled() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("layaUiFixture") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.runOnMainSync { AppSettings.setOnboardingComplete() }
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        fun nodes(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = if (node == null) emptyList() else
            listOf(node) + (0 until node.childCount).flatMap { nodes(node.getChild(it)) }
        fun find(label: String): AccessibilityNodeInfo? {
            val deadline = SystemClock.uptimeMillis() + 15_000
            do {
                val all = nodes(instrumentation.uiAutomation.rootInActiveWindow)
                // Prefer visible labels: Settings also has a Search icon description.
                (all.firstOrNull { it.text?.toString() == label }
                    ?: all.firstOrNull { it.contentDescription?.toString() == label })?.let { return it }
                SystemClock.sleep(150)
            } while (SystemClock.uptimeMillis() < deadline)
            return null
        }
        fun click(label: String) {
            var node = find(label) ?: throw AssertionError("UI missing: $label")
            while (!node.isClickable && node.parent != null) node = node.parent
            assertTrue("Unable to click $label", node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            SystemClock.sleep(900)
        }
        assertNotNull("Home tab must appear", find("홈"))
        click("설정")
        assertNotNull("Shared Sources category must appear", find("음원과 연결"))
        click("음원과 연결")
        assertNotNull("Playback route must be wired", find("재생 경로"))
        instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        SystemClock.sleep(900)
        assertNotNull("Back returns to Settings", find("음원과 연결"))
        click("검색")
        assertNotNull("Music and public YouTube must have distinct labels", find("YouTube Music"))
        assertNotNull("Public YouTube source must be available", find("YouTube"))
        assertNotNull("App must still own the screen", instrumentation.uiAutomation.rootInActiveWindow)
    }
}
