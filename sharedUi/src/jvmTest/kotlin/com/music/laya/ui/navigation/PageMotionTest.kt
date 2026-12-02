package com.music.laya.ui.navigation

import kotlin.test.*

class PageMotionTest {
    @Test fun nestedPagesPushAndPopOverTheirActualParent() {
        assertEquals(PageMotion.Push, pageMotion(listOf("home", "settings"), listOf("home", "settings", "sources"), 0, 0, 4))
        assertEquals(PageMotion.Pop, pageMotion(listOf("home", "settings", "sources"), listOf("home", "settings"), 0, 0, 4))
    }
    @Test fun searchRisesOverSettingsAndDropsBackToTheChosenTab() {
        assertEquals(PageMotion.Rise, pageMotion(listOf("home", "settings"), listOf("search"), 0, 4, 4))
        assertEquals(PageMotion.Drop, pageMotion(listOf("search", "album"), listOf("library"), 4, 3, 4))
    }
    @Test fun ordinaryTabsSlideEvenWhenLeavingAPushedPage() {
        assertEquals(PageMotion.Slide, pageMotion(listOf("home", "settings"), listOf("library"), 0, 3, 4))
    }
}
