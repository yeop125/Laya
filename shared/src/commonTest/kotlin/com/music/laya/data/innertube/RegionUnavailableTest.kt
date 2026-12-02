package com.music.laya.data.innertube

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegionUnavailableTest {

    // FEmusic_home as answered to a Korean IP without Premium (trimmed).
    private val refused = """
        {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
          {"messageRenderer":{"text":{"runs":[{"text":"현재 위치한 지역에서는 YouTube Music이 Premium 회원에게만 제공됩니다."}]},
           "icon":{"iconType":"MUSIC_UNAVAILABLE"},
           "button":{"buttonRenderer":{"text":{"runs":[{"text":"Premium 구매"}]}}}}}
        ]}}}}]}}}
    """

    @Test
    fun readsYouTubesOwnWording() {
        assertEquals(
            "현재 위치한 지역에서는 YouTube Music이 Premium 회원에게만 제공됩니다.",
            regionUnavailableMessage(Json.parseToJsonElement(refused)),
        )
    }

    @Test
    fun otherMessagesAreNotARegionRefusal() {
        // An empty library also answers with a messageRenderer, under another icon.
        val empty = """{"contents":{"messageRenderer":{"text":{"runs":[{"text":"No songs yet"}]},"icon":{"iconType":"LIBRARY_MUSIC"}}}}"""
        assertNull(regionUnavailableMessage(Json.parseToJsonElement(empty)))
        assertNull(regionUnavailableMessage(Json.parseToJsonElement("""{"contents":{"musicShelfRenderer":{}}}""")))
    }
}
