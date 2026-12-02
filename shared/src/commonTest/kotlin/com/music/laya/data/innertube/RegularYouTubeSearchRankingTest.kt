package com.music.laya.data.innertube

import com.music.laya.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegularYouTubeSearchRankingTest {
    private fun hit(
        id: String,
        title: String,
        channel: String,
        duration: String = "4:10",
        artistBadge: Boolean = false,
        verified: Boolean = false,
        type: String? = null,
    ) = RegularYouTubeSearchHit(
        Song(videoId = id, title = title, artist = channel, thumbnailUrl = null, durationText = duration),
        officialArtist = artistBadge,
        verifiedChannel = verified,
        musicVideoType = type,
    )

    @Test
    fun originalArtistAudioWinsForKoreanQueryAndEnglishReleaseTitle() {
        val ordinary = listOf(
            hit("fan", "#안녕 - 너의 번호를 누르고 (Prod. 영화처럼) [가사]", "용키"),
            hit("loop", "김나영 - 너의 번호를 누르고 한시간 듣기", "팬채널", "1:00:08"),
            hit("karaoke", "[TJ노래방] 너의 번호를 누르고", "TJ노래방"),
            hit("other", "[MV] 김나영 - 너의 번호를 누르고", "SUPER SOUND Bugs!", "4:28", verified = true),
            hit("otherOfficial", "너의 번호를 누르고", "김나영", "4:28", artistBadge = true, type = "OMV"),
            hit("episode", "대표곡으로 전하는 마지막 안녕 | 너의 번호를 누르고", "#안녕_OFFICIAL", "5:50", artistBadge = true),
        )
        val original = hit("original", "Dial Your Number", "#안녕_OFFICIAL", "4:08", artistBadge = true)
        val instrumental = hit("inst", "Dial Your Number (Instrumental)", "#안녕_OFFICIAL", "4:08", artistBadge = true)

        assertEquals("original", RegularYouTubeSearchRanking.rank("너의 번호를 누르고", ordinary, listOf(original, instrumental)).first().song.videoId)
        assertTrue(RegularYouTubeSearchRanking.rank("너의 번호를 누르고", ordinary + instrumental + original)
            .last().song.videoId in setOf("loop", "karaoke", "inst"))
        assertEquals("너의 번호를 누르고 #안녕 official audio", RegularYouTubeSearchRanking.followupQuery("너의 번호를 누르고", ordinary))
        assertNull(RegularYouTubeSearchRanking.followupQuery("너의 번호를 누르고", ordinary + original))
        assertEquals("original", RegularYouTubeSearchRanking.rank("#안녕 너의 번호를 누르고", ordinary, listOf(original)).first().song.videoId)
    }

    @Test
    fun promotesAnotherRecordingAndRejectsAnUnrelatedSameArtistRelease() {
        val upload = hit("fan", "tripleS - 연애소설 (Love Soseol)", "someone", "2:59")
        val original = hit("official", "Love Soseol", "tripleS - Topic", "2:59")
        val differentSong = hit("different", "Rhodanthe", "tripleS - Topic", "3:16")
        assertEquals("연애소설 tripleS official audio", RegularYouTubeSearchRanking.followupQuery("연애소설", listOf(upload)))
        val result = RegularYouTubeSearchRanking.rank("연애소설", listOf(upload), listOf(differentSong, original))
        assertEquals(listOf("official", "fan"), result.map { it.song.videoId })
    }

    @Test
    fun respectsExplicitVersionQueriesAndKeepsUnrelatedOfficialVideosBelowMatchingMusic() {
        val fan = hit("fan", "BAMBOLEO Official Audio", "unverified uploader", "3:29")
        val song = hit("song", "BAMBOLEO", "Red Velvet - Topic", "3:29")
        val live = hit("live", "BAMBOLEO (Live)", "Red Velvet", "3:38", artistBadge = true)
        val unrelated = hit("other", "Feel My Rhythm", "Red Velvet", "3:30", artistBadge = true)
        assertEquals("song", RegularYouTubeSearchRanking.rank("BAMBOLEO", listOf(fan, unrelated, live, song)).first().song.videoId)
        assertEquals("live", RegularYouTubeSearchRanking.rank("BAMBOLEO Live", listOf(song, fan, live)).first().song.videoId)
        assertNull(RegularYouTubeSearchRanking.followupQuery("BAMBOLEO Live", listOf(song)))
    }
}
