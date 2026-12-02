package com.music.laya

import com.music.laya.data.AppProxyScope
import com.music.laya.ui.navigation.PhoneTabs
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneTabsTest {
    @Test fun onlyNoProxyHidesDiscoveryTabs() {
        assertEquals(listOf(0, 3, 4), PhoneTabs.visible(AppProxyScope.OFF))
        assertEquals(listOf(0, 1, 2, 3, 4), PhoneTabs.visible(AppProxyScope.LISTS_ONLY))
        assertEquals(listOf(0, 1, 2, 3, 4), PhoneTabs.visible(AppProxyScope.ALL))
    }

    @Test fun libraryAndSearchKeepTheirIdentityWhenVisiblePositionsChange() {
        val direct = PhoneTabs.visible(AppProxyScope.OFF)
        val proxied = PhoneTabs.visible(AppProxyScope.ALL)
        assertEquals(PhoneTabs.LIBRARY, direct[1])
        assertEquals(PhoneTabs.LIBRARY, proxied[3])
        assertEquals(PhoneTabs.SEARCH, direct[2])
        assertEquals(PhoneTabs.SEARCH, proxied[4])
    }
}
