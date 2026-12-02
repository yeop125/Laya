package com.music.laya.data.innertube

import com.music.laya.data.model.Song
import com.music.laya.data.model.durationMillis
import com.music.laya.platform.normalizeNfkc
import kotlin.math.abs

/** Search-only evidence from the web result. The uploader is not always the track's artist. */
data class RegularYouTubeSearchHit(
    val song: Song,
    val officialArtist: Boolean = false,
    val verifiedChannel: Boolean = false,
    val musicVideoType: String? = null,
)

/** Ranks the original recording ahead of related uploads without changing playback matching. */
object RegularYouTubeSearchRanking {
    private val creditSeparator = Regex("\\s+[-–—|]\\s+")
    private val releaseMarker = Regex("\\b(official audio|official music video|official mv|m/v|mv)\\b|뮤직비디오")
    private val variantMarkers = listOf(
        Regex("\\b(karaoke|tj|instrumental|inst|mr)\\b|노래방|반주"),
        Regex("\\b(cover|remix|sped up|slowed|nightcore)\\b|커버|리믹스"),
        Regex("\\b(live|liveclip|acoustic|concert|performance)\\b|라이브|직캠|공연"),
        Regex("\\b(lyrics|lyric video|reaction|edit)\\b|가사|자막|리액션"),
        Regex("\\b(1 hour|one hour|loop)\\b|한\\s*시간|1\\s*시간|반복"),
    )

    private data class Reference(val artist: String, val duration: Long)
    private data class Order(val release: Int, val originalArtist: Boolean, val alternateUpload: Boolean)

    fun rank(
        query: String,
        ordinary: List<RegularYouTubeSearchHit>,
        extra: List<RegularYouTubeSearchHit> = emptyList(),
    ): List<RegularYouTubeSearchHit> {
        val references = references(query, ordinary)
        val target = normalized(query)
        val originalIds = ordinary.mapTo(HashSet()) { it.song.videoId }
        val ranked = (ordinary + extra).distinctBy { it.song.videoId }
            .map { it to order(query, target, references, it) }
            .filter { (hit, order) -> hit.song.videoId in originalIds || order.release > 0 }
        if (ranked.none { it.second.release > 0 }) return ordinary
        return ranked.sortedWith(
            compareByDescending<Pair<RegularYouTubeSearchHit, Order>> { it.second.release > 0 && it.second.originalArtist }
                .thenByDescending { it.second.release }
                .thenBy { it.second.alternateUpload },
        ).map { it.first }
    }

    /** One focused lookup if the first response did not surface a relevant official upload. */
    fun followupQuery(query: String, ordinary: List<RegularYouTubeSearchHit>): String? {
        val target = normalized(query)
        if (target.length < 2 || variantMarkers.any { it.containsMatchIn(query.lowercase()) }) return null
        val references = references(query, ordinary)
        val hasOfficialMatch = ordinary.any {
            val match = order(query, target, references, it)
            if (references.isEmpty()) match.release >= 2 else match.originalArtist && match.release == 3
        }
        if (hasOfficialMatch) return null
        val credit = references.firstOrNull()?.artist.orEmpty()
        return listOf(query.trim(), credit.takeUnless { containsTitle(target, normalized(it)) }.orEmpty(), "official audio")
            .filter(String::isNotBlank).joinToString(" ")
    }

    private fun references(query: String, ordinary: List<RegularYouTubeSearchHit>): List<Reference> {
        val target = normalized(query)
        if (target.length < 2) return emptyList()
        return ordinary.take(12).mapNotNull { hit ->
            val song = hit.song
            val duration = song.durationMillis().takeIf { it in 30_000L..900_000L } ?: return@mapNotNull null
            val parts = song.title.split(creditSeparator, limit = 2)
            // An upload can supply the written credit and approximate duration, never official status.
            val credit = if (parts.size == 2) when {
                containsTitle(normalized(parts[1]), titleQuery(target, parts[0])) -> parts[0]
                normalized(parts[0]) == titleQuery(target, parts[1]) -> parts[1]
                else -> null
            } else null
            val writtenArtist = credit?.trim()?.takeIf {
                it.length in 2..64 && it.none { char -> char in "[]()" }
            }
            val artist = writtenArtist ?: song.artist.takeIf {
                (hit.officialArtist || hit.musicVideoType == "ATV") && normalized(song.title) == titleQuery(target, song.artist)
            } ?: return@mapNotNull null
            Reference(artist, duration)
        }.distinctBy { artistKey(it.artist) }
    }

    private fun order(
        query: String,
        target: String,
        references: List<Reference>,
        hit: RegularYouTubeSearchHit,
    ): Order {
        val song = hit.song
        val title = song.title.lowercase()
        val alternate = song.durationMillis() >= 1_800_000L || variantMarkers.any {
            it.containsMatchIn(title) && !it.containsMatchIn(query.lowercase())
        }
        if (alternate || target.isBlank()) return Order(0, false, alternate)
        val artist = artistKey(song.artist)
        val reference = references.firstOrNull()
        val originalArtist = artist.isNotBlank() && artist == reference?.artist?.let(::artistKey)
        val duration = song.durationMillis()
        val sameDuration = duration > 0 && reference?.let { abs(it.duration - duration) <= 5_000L } == true
        val topic = song.artist.endsWith(" - Topic", ignoreCase = true)
        val officialArtist = hit.officialArtist || (hit.verifiedChannel && originalArtist && sameDuration)
        val typedMusic = hit.musicVideoType == "ATV" || hit.musicVideoType == "OMV"
        val wantedTitle = titleQuery(target, song.artist)
        val normalizedTitle = normalized(song.title)
        val translatedMatch = originalArtist && sameDuration && (officialArtist || typedMusic || topic) &&
            (hasEastAsianLetters(wantedTitle) != hasEastAsianLetters(normalizedTitle))
        if (!translatedMatch && !containsTitle(normalizedTitle, wantedTitle)) return Order(0, false, false)
        val release = when {
            hit.musicVideoType == "ATV" || topic -> 3
            translatedMatch && hit.musicVideoType != "OMV" && !releaseMarker.containsMatchIn(title) -> 3
            hit.musicVideoType == "OMV" || officialArtist -> 2
            hit.verifiedChannel && releaseMarker.containsMatchIn(title) -> 1
            else -> 0
        }
        return Order(release, originalArtist, false)
    }

    private fun normalized(text: String): String = normalizeNfkc(text).lowercase()
        .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
        .split(' ').filter(String::isNotBlank).joinToString(" ")

    private fun artistName(name: String): String = normalized(name)
        .removeSuffix(" official artist channel").removeSuffix(" official").removeSuffix(" topic")

    private fun artistKey(name: String): String = artistName(name).replace(" ", "")

    private fun titleQuery(query: String, artist: String): String {
        val credit = artistName(artist)
        if (credit.isEmpty() || credit == query) return query
        return query.removePrefix("$credit ").removeSuffix(" $credit")
    }

    private fun hasEastAsianLetters(text: String): Boolean =
        text.any { it.code in 0x3040..0x9FFF || it.code in 0xAC00..0xD7A3 }

    private fun containsTitle(title: String, query: String): Boolean =
        query.isNotBlank() && (" $title ".contains(" $query ") ||
            (query.length >= 4 && hasEastAsianLetters(query) &&
                title.replace(" ", "").contains(query.replace(" ", ""))))
}
