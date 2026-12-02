package com.music.laya.ui.navigation

import com.music.laya.data.AppProxyScope

/** Logical tab identities stay fixed when the proxy changes the visible set. */
internal object PhoneTabs {
    const val HOME = 0
    const val EXPLORE = 1
    const val RADIO = 2
    const val LIBRARY = 3
    const val SEARCH = 4

    fun visible(scope: AppProxyScope): List<Int> = when (scope) {
        AppProxyScope.OFF -> listOf(HOME, LIBRARY, SEARCH)
        AppProxyScope.LISTS_ONLY, AppProxyScope.ALL -> listOf(HOME, EXPLORE, RADIO, LIBRARY, SEARCH)
    }
}
