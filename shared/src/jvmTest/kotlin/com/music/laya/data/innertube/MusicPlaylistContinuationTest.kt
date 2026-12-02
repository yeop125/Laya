package com.music.laya.data.innertube

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MusicPlaylistContinuationTest {
    @Test
    fun usesPlaylistBrowseTokenAfterFirstSong() {
        val root = Json.parseToJsonElement("""
            {"contents":{"twoColumnBrowseResultsRenderer":{"secondaryContents":{"sectionListRenderer":{"contents":[
                {"musicPlaylistShelfRenderer":{"contents":[
                    ${song("first")},
                    {"continuationItemRenderer":{"continuationEndpoint":{"commandExecutorCommand":{"commands":[
                        {"continuationCommand":{"request":"CONTINUATION_REQUEST_TYPE_SEARCH","token":"other"}},
                        {"continuationCommand":{"request":"CONTINUATION_REQUEST_TYPE_BROWSE","token":"page-two"}}
                    ]}}}}
                ]}}
            ]}}}}}
        """)
        val page = checkNotNull(InnertubeParser.parsePlaylistShelf(root))
        assertEquals(listOf("first"), page.songs.map { it.videoId })
        assertEquals("page-two", page.continuation)
    }

    @Test
    fun scopesAppendedRowsAndTokenToThePlaylist() {
        val root = Json.parseToJsonElement("""
            {"onResponseReceivedActions":[
                {"appendContinuationItemsAction":{"continuationItems":[
                    ${song("second")},
                    {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"page-three"}}}}
                ]}},
                {"appendContinuationItemsAction":{"continuationItems":[
                    {"musicShelfRenderer":{"contents":[${song("suggestion")}]}}
                ]}}
            ]}
        """)
        val page = checkNotNull(InnertubeParser.parsePlaylistShelf(root))
        assertEquals(listOf("second"), page.songs.map { it.videoId })
        assertEquals("page-three", page.continuation)
    }

    @Test
    fun ignoresReloadTokenFromSuggestions() {
        val root = Json.parseToJsonElement("""
            {"continuationContents":{"musicPlaylistShelfContinuation":{"contents":[${song("last")}]},
                "sectionListContinuation":{"contents":[{"musicShelfRenderer":{
                    "title":{"runs":[{"text":"Suggestions"}]},
                    "contents":[${song("suggestion")}],
                    "continuations":[{"reloadContinuationData":{"continuation":"reload"}}]
                }}]}
            }}
        """)
        val page = checkNotNull(InnertubeParser.parsePlaylistShelf(root))
        assertEquals(listOf("last"), page.songs.map { it.videoId })
        assertEquals(listOf("suggestion"), page.suggested.map { it.videoId })
        assertNull(page.continuation)
    }

    private fun song(id: String) = """
        {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song"}]}}}
        ]}}
    """
}
