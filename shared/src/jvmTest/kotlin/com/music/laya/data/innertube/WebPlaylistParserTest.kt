package com.music.laya.data.innertube

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebPlaylistParserTest {
    @Test
    fun readsLockupVideosAndUsesTheTokenInsideTheirSection() {
        val root = Json.parseToJsonElement("""
            {"contents":{"sectionListRenderer":{"contents":[
                {"itemSectionRenderer":{"contents":[${lockup("example1234")},${token("next-video-page")}]}},
                ${token("other-section")}
            ]}}}
        """)
        val page = InnertubeParser.parseWebPlaylist(root)
        val song = page.songs.single()
        assertEquals(1, page.videoRows)
        assertEquals("example1234", song.videoId)
        assertEquals("Track", song.title)
        assertEquals("Artist", song.artist)
        assertEquals("UCabcdefghijklmnopqrstuv", song.artistId)
        assertEquals("4:01", song.durationText)
        assertEquals("https://i.ytimg.com/art.jpg", song.thumbnailUrl)
        assertEquals("next-video-page", page.continuation)
    }

    @Test
    fun readsAppendedVideosAndKeepsPagingWhenThePageOnlyHasAToken() {
        fun parse(rows: String) = InnertubeParser.parseWebPlaylist(Json.parseToJsonElement("""
            {"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[$rows]}}]}
        """))
        val page = parse("${lockup("example1235")},${token("third")}")
        assertEquals(listOf("example1235"), page.songs.map { it.videoId })
        assertEquals("third", page.continuation)
        assertEquals("fourth", parse(token("fourth")).continuation)
    }

    @Test
    fun preservesDuplicatePlaylistEntriesInLegacyResponses() {
        val video = """{"playlistVideoRenderer":{"videoId":"example1234","title":{"simpleText":"Track"}}}"""
        val root = Json.parseToJsonElement("""
            {"continuationContents":{"playlistVideoListContinuation":{"contents":[$video,$video]}}}
        """)
        val page = InnertubeParser.parseWebPlaylist(root)
        assertEquals(listOf("example1234", "example1234"), page.songs.map { it.videoId })
        assertNull(page.continuation)
    }

    @Test
    fun readsMixRowsWithoutIncludingTheViewCountInTheArtist() {
        val row = Json.parseToJsonElement("""
            {"playlistPanelVideoRenderer":{"videoId":"example1234",
                "title":{"simpleText":"Artist - Track (Official Video)"},
                "longBylineText":{"runs":[
                    {"text":"Artist","navigationEndpoint":{"browseEndpoint":{"browseId":"UCabcdefghijklmnopqrstuv"}}},
                    {"text":" • 2M views"}
                ]},"lengthText":{"simpleText":"3:07"}
            }}
        """)
        val song = checkNotNull(InnertubeParser.parseWebVideoRow(row))
        assertEquals("Track", song.title)
        assertEquals("Artist", song.artist)
        assertEquals("UCabcdefghijklmnopqrstuv", song.artistId)
        assertEquals("3:07", song.durationText)
        assertTrue(song.isRegularYouTube)
    }

    @Test
    fun readsChannelUploadsAndIgnoresNonVideoCards() {
        val row = Json.parseToJsonElement("""
            {"gridVideoRenderer":{"videoId":"example1234","title":{"simpleText":"Track"},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/art.jpg"}]},
                "lengthText":{"simpleText":"3:15"}}}
        """)
        val song = checkNotNull(InnertubeParser.parseWebVideoRow(row))
        assertEquals("3:15", song.durationText)
        assertEquals("https://i.ytimg.com/art.jpg", song.thumbnailUrl)
        val album = Json.parseToJsonElement(lockup("example1234").replace("LOCKUP_CONTENT_TYPE_VIDEO", "LOCKUP_CONTENT_TYPE_ALBUM"))
        assertNull(InnertubeParser.parseWebVideoRow(album))
    }

    private fun lockup(id: String) = """
        {"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_VIDEO",
            "metadata":{"lockupMetadataViewModel":{"title":{"content":"Track"},"metadata":{"contentMetadataViewModel":{
                "metadataRows":[{"metadataParts":[{"text":{"content":"Artist - Topic","commandRuns":[
                    {"onTap":{"innertubeCommand":{"browseEndpoint":{"browseId":"UCabcdefghijklmnopqrstuv"}}}}
                ]}}]}]
            }}}},
            "contentImage":{"thumbnailViewModel":{"image":{"sources":[{"url":"https://i.ytimg.com/art.jpg"}]},
                "overlays":[{"thumbnailBottomOverlayViewModel":{"badges":[{"thumbnailBadgeViewModel":{"text":"4:01"}}]}}]
            }}
        }}
    """

    private fun token(value: String) = """
        {"continuationItemViewModel":{"continuationCommand":{"innertubeCommand":{"continuationCommand":{"token":"$value"}}}}}
    """
}
