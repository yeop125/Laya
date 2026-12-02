package com.music.laya

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.laya.data.AppProxyScope
import com.music.laya.data.settings.AppSettings
import com.music.laya.proxy.AppProxyStore
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Physical taps, including while pages are moving; accessibility clicks bypass hit testing. */
@RunWith(AndroidJUnit4::class)
class AndroidNavigationRegressionTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun finishPages() {
        instrumentation.runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().toList().forEach { it.finish() }
        }
        SystemClock.sleep(400)
    }
    private fun nodes(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = if (node == null) emptyList() else
        listOf(node) + (0 until node.childCount).flatMap { nodes(node.getChild(it)) }

    private fun find(label: String, timeout: Long = 15_000): AccessibilityNodeInfo? {
        val until = SystemClock.uptimeMillis() + timeout
        do {
            if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.clearCache()
            val all = nodes(instrumentation.uiAutomation.rootInActiveWindow).asReversed().filter { it.isVisibleToUser }
            fun bottom(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen).bottom
            (all.filter { it.text?.toString() == label }.maxByOrNull(::bottom)
                ?: all.filter { it.contentDescription?.toString() == label }.maxByOrNull(::bottom))?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < until)
        return null
    }

    private fun tap(label: String, settle: Long = 180) {
        val node = find(label) ?: throw AssertionError("Missing $label")
        val bounds = Rect().also(node::getBoundsInScreen)
        assertFalse("$label has a real touch target", bounds.isEmpty)
        android.util.Log.i("LayaNavTest", "tap $label $bounds")
        val now = SystemClock.uptimeMillis()
        for ((action, time) in listOf(MotionEvent.ACTION_DOWN to now, MotionEvent.ACTION_UP to now + 60)) {
            val event = MotionEvent.obtain(now, time, action, bounds.exactCenterX(), bounds.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true))
            event.recycle()
        }
        SystemClock.sleep(settle)
    }

    private fun dismissSearchKeyboard() {
        var visible = false
        fun readIme() = instrumentation.runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().first()
            visible = androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
                ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
        }
        val showDeadline = SystemClock.uptimeMillis() + 10_000
        do { readIme(); if (!visible) SystemClock.sleep(100) } while (!visible && SystemClock.uptimeMillis() < showDeadline)
        assertTrue("Settled Search must show its keyboard", visible)
        instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        val hideDeadline = SystemClock.uptimeMillis() + 10_000
        do { SystemClock.sleep(100); readIme() } while (visible && SystemClock.uptimeMillis() < hideDeadline)
        assertFalse("Dismissed keyboard must release the tab bar", visible)
        instrumentation.uiAutomation.waitForIdle(350, 5000)
    }

    private fun dragLibraryToSearch() {
        val start = Rect().also { find("보관함")!!.getBoundsInScreen(it) }
        val end = Rect().also { find("검색")!!.getBoundsInScreen(it) }
        val now = SystemClock.uptimeMillis()
        for (step in 0..8) {
            val action = when (step) { 0 -> MotionEvent.ACTION_DOWN; 8 -> MotionEvent.ACTION_UP; else -> MotionEvent.ACTION_MOVE }
            val x = start.exactCenterX() + (end.exactCenterX() - start.exactCenterX()) * step / 8f
            val event = MotionEvent.obtain(now, now + step * 40, action, x, start.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true))
            event.recycle()
            SystemClock.sleep(40)
        }
        assertNotNull("Dragging must open Search using the current tab geometry", find("YouTube Music"))
        dismissSearchKeyboard()
    }

    private fun checkScope(scope: AppProxyScope, glass: Boolean = true) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("layaUiFixture") == "true")
        val previousGlass = AppSettings.liquidGlass.value
        val previous = AppProxyStore.scope(context)
        instrumentation.runOnMainSync { AppSettings.setOnboardingComplete(); AppSettings.setLiquidGlass(glass); AppProxyStore.saveScope(context, scope) }
        try {
            finishPages()
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
                assertNotNull(find("홈"))
                if (scope == AppProxyScope.OFF) {
                    assertNull(find(context.getString(R.string.explore), 400)); assertNull(find(context.getString(R.string.radio), 400))
                } else {
                    assertNotNull("$scope keeps Explore", find(context.getString(R.string.explore)))
                    assertNotNull("$scope keeps Radio", find(context.getString(R.string.radio)))
                }
                instrumentation.uiAutomation.takeScreenshot()?.let { image ->
                    java.io.FileOutputStream(java.io.File(context.cacheDir, "navigation-$scope.png")).use {
                        image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                    image.recycle()
                }
                tap("보관함", 900)
                dragLibraryToSearch()
                repeat(if (glass) 4 else 1) {
                    tap("보관함", 900)
                    assertNotNull("Library body must be visible", find("다운로드"))
                    tap("설정")
                    assertNotNull("Settings replaces Library", find("음원과 연결"))
                    tap("검색", 900)
                    assertNotNull("Search replaces Settings/Library", find("YouTube Music"))
                    assertNotNull(find("YouTube"))
                    dismissSearchKeyboard()
                }
        } finally {
            finishPages()
            val keep = InstrumentationRegistry.getArguments().getString("keepProxyScope")?.let(AppProxyScope::valueOf)
            AppProxyStore.saveScope(context, keep ?: previous)
            instrumentation.runOnMainSync { AppSettings.setLiquidGlass(previousGlass) }
        }
    }

    @Test fun plainBarRoutesTapsAndDragsForEveryScope() {
        AppProxyScope.entries.forEach { checkScope(it, glass = false) }
    }

    @Test fun allProxyKeepsFiveTabsAndRoutesTouchesToTheRightPages() = checkScope(AppProxyScope.ALL)
    @Test fun listsOnlyKeepsFiveTabsAndRoutesTouchesToTheRightPages() = checkScope(AppProxyScope.LISTS_ONLY)
    @Test fun noProxyKeepsThreeTabsAndRoutesTouchesToTheRightPages() = checkScope(AppProxyScope.OFF)
}
