package com.music.laya.desktop

import com.music.laya.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The case that made addons useless outside search. */
class DesktopMatcherTest {

    private val youtubeRow = Song(
        videoId = "kb_6Vz-k7Wc",
        title = "Tera Mera Rishta -  New Version (From \"Awarapan 2\")",
        artist = "Mithoon, Saaj Bhatt, Sayeed Quadri & Mustafa Zahid",
        thumbnailUrl = null,
    )

    private val koreanTitle = Song(
        videoId = "stayc",
        title = "색안경 (STEREOTYPE)",
        artist = "STAYC(스테이씨)",
        thumbnailUrl = null,
        durationText = "3:12",
    )

    @Test
    fun aKoreanTitleIsAskedForByBothItsNames() {
        // Once nothing at all: every Hangul letter was dropped and the English name in brackets
        // was thrown away as packaging.
        val queries = DesktopTrackMatcher.queries(koreanTitle)
        assertEquals(listOf("색안경 stayc", "색안경", "stereotype stayc", "stereotype"), queries)
    }

    @Test
    fun aKoreanTitleMatchesTheCatalogueEntryUnderItsEnglishName() {
        val tidal = Song(videoId = "lossless:tidal:1", title = "STEREOTYPE", artist = "STAYC", thumbnailUrl = null, durationText = "3:11")
        assertNotNull(DesktopTrackMatcher.best(listOf(tidal), koreanTitle))
        val hangul = Song(videoId = "lossless:tidal:2", title = "색안경", artist = "스테이씨", thumbnailUrl = null, durationText = "3:12")
        assertNotNull(DesktopTrackMatcher.best(listOf(hangul), koreanTitle))
    }

    @Test
    fun anotherSongIsNotTakenForAKoreanTitle() {
        val other = Song(videoId = "lossless:tidal:3", title = "ASAP", artist = "STAYC", thumbnailUrl = null, durationText = "3:12")
        assertNull(DesktopTrackMatcher.best(listOf(other), koreanTitle))
    }

    @Test
    fun aVersionIsAskedForByAllOfItsWords() {
        val solo = Song(videoId = "13OcyTDR4D8", title = "I (Solo Version)", artist = "TAEYEON", thumbnailUrl = null)
        assertEquals(listOf("i solo version taeyeon", "i solo version"), DesktopTrackMatcher.queries(solo))
    }

    @Test
    fun aOneLetterArtistIsStillAnotherArtist() {
        val target = Song(videoId = "ZO1xdXOXarc", title = "봄날", artist = "BTS (방탄소년단)", thumbnailUrl = null, durationText = "4:34")
        val other = Song(videoId = "lossless:tidal:1", title = "봄날", artist = "I", thumbnailUrl = null, durationText = "4:30")
        assertNull(DesktopTrackMatcher.best(listOf(other), target))
        val bts = Song(videoId = "lossless:tidal:2", title = "봄날", artist = "BTS", thumbnailUrl = null, durationText = "4:34")
        assertNotNull(DesktopTrackMatcher.best(listOf(other, bts), target))
    }

    @Test
    fun aLanguageVersionIsNotTakenForTheOriginal() {
        val target = Song(videoId = "p43JQCjf584", title = "TT", artist = "TWICE", thumbnailUrl = null, durationText = "3:34")
        val japanese = Song(videoId = "lossless:qobuz:1", title = "TT (Japanese Ver.)", artist = "Twice", thumbnailUrl = null, durationText = "3:34")
        assertNull(DesktopTrackMatcher.best(listOf(japanese), target))
        val original = Song(videoId = "lossless:qobuz:2", title = "TT", artist = "Twice", thumbnailUrl = null, durationText = "3:34")
        assertNotNull(DesktopTrackMatcher.best(listOf(japanese, original), target))
        // Asked for the Japanese version, the Japanese version still matches, whichever spelling.
        val askedJapanese = target.copy(title = "TT (Japanese Version)")
        assertNotNull(DesktopTrackMatcher.best(listOf(japanese), askedJapanese))
    }

    @Test
    fun accentsStillFoldIntoThePlainLetters() {
        val target = Song(videoId = "b", title = "Déjà Vu", artist = "Beyoncé", thumbnailUrl = null, durationText = "4:00")
        val plain = Song(videoId = "c", title = "Deja Vu", artist = "Beyonce", thumbnailUrl = null, durationText = "4:00")
        assertNotNull(DesktopTrackMatcher.best(listOf(plain), target))
    }

    @Test
    fun aCatalogueIsAskedForTheTitleWithoutItsPackaging() {
        val queries = DesktopTrackMatcher.queries(youtubeRow)

        // The film, and the four-way credit, are not part of the question.
        assertEquals(listOf("tera mera rishta new version mithoon", "tera mera rishta new version"), queries)
    }

    @Test
    fun theCatalogueListingOfTheSameTakeMatchesADecoratedYouTubeTitle() {
        // What JioSaavn actually files this under, film and extra credits and upload decoration all
        // absent.
        val catalogueRow = Song(
            videoId = "jiosaavn:wfTj8NYC",
            title = "Tera Mera Rishta - New Version",
            artist = "Mithoon",
            thumbnailUrl = null,
            durationText = "6:05",
        )

        assertNotNull(DesktopTrackMatcher.best(listOf(catalogueRow), youtubeRow))
    }

    @Test
    fun aDifferentTakeOfTheSameSongIsStillRefused() {
        // "New Version" is a take, so the plain listing is a different recording and must not stand
        // in for it.
        val plainListing = Song("jiosaavn:other", "Tera Mera Rishta", "Mithoon", null)

        assertNull(DesktopTrackMatcher.best(listOf(plainListing), youtubeRow))
    }

    @Test
    fun theUploadConventionOfArtistFirstIsUnderstood() {
        // "Artist - Title" hands the title over to the tail rather than eating it, so this is the
        // same recording as a catalogue's plain listing.
        val upload = Song("v", "Mithoon - Tera Mera Rishta (Official Video)", "Mithoon", null)

        assertEquals("tera mera rishta", DesktopTrackMatcher.searchableTitle(upload.title, upload.artist))
    }

    @Test
    fun aTakeIsIdentityAndHasToAgree() {
        val target = Song("v", "Song Title", "An Artist", null)
        val live = Song("a", "Song Title (Live)", "An Artist", null)
        val album = Song("b", "Song Title", "An Artist", null)

        // Asking for the album cut must not land on the live take…
        assertNull(DesktopTrackMatcher.best(listOf(live), target))
        // …and asking for the live take must not land on the album cut.
        assertNull(DesktopTrackMatcher.best(listOf(album), live))
        assertNotNull(DesktopTrackMatcher.best(listOf(album), target))
    }

    @Test
    fun packagingThatOnlyLooksLikeATakeIsIgnored() {
        val target = Song("v", "Song Title (Album Version)", "An Artist", null)
        val plain = Song("a", "Song Title", "An Artist", null)

        // "Album Version" describes the ordinary release; treating it as a take would stop a source
        // ever matching the plain listing.
        assertNotNull(DesktopTrackMatcher.best(listOf(plain), target))
    }

    @Test
    fun anUploadsTrailingLabelIsNotPartOfTheTitle() {
        assertEquals("paniyon sa", DesktopTrackMatcher.searchableTitle("Paniyon Sa Full Song", ""))
        // Never stripped to nothing: a track really called "Song" keeps its name.
        assertEquals("song", DesktopTrackMatcher.searchableTitle("Song", ""))
    }

    @Test
    fun onlyTheFirstCreditedArtistGoesIntoTheQuery() {
        assertEquals("mithoon", DesktopTrackMatcher.primaryArtist("Mithoon, Saaj Bhatt & Sayeed Quadri"))
        assertEquals("arijit singh", DesktopTrackMatcher.primaryArtist("Arijit Singh feat. Someone"))
    }
}
