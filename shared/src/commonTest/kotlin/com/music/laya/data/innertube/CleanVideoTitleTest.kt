package com.music.laya.data.innertube

import kotlin.test.Test
import kotlin.test.assertEquals

class CleanVideoTitleTest {
    private fun clean(title: String, channel: String) = InnertubeParser.cleanVideoTitle(title, channel)

    @Test fun dropsVideoTags() {
        assertEquals("Supernova" to "aespa", clean("[MV] Supernova", "aespa"))
        assertEquals("Supernova" to "aespa", clean("aespa - Supernova (Official Music Video)", "aespa"))
        assertEquals("Love Soseol" to "tripleS", clean("Love Soseol M/V", "tripleS"))
    }

    @Test fun readsTheQuotedSongAfterTheArtist() {
        assertEquals("DANCING ALONE" to "KiiiKiii", clean("KiiiKiii 키키 'DANCING ALONE' MV", "KiiiKiii"))
    }

    @Test fun keepsFeaturesAndTopicChannels() {
        assertEquals("thanks, my day is ruined (feat. Clearcast)" to "Alex Andre",
            clean("thanks, my day is ruined (feat. Clearcast)", "Alex Andre - Topic"))
        assertEquals("Orbit Pop" to "aespa", clean("Orbit Pop", "aespa - Topic"))
    }
}
