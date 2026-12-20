package com.music.laya.desktop

import com.music.laya.data.model.Song
import com.music.laya.data.model.durationMillis
import java.util.Locale
import kotlin.math.abs

/** Conservative cross-catalogue matching for source fallback. */
internal object DesktopTrackMatcher {

    /** A title split into what it is and what is said about it. */
    internal data class TitleParts(
        val words: List<String>,
        val core: String,
        val versions: Set<String>,
        /**
         * A bracketed aside in the other script from the title — `색안경 (STEREOTYPE)`, or
         * `Stereotype (색안경)` — which is the same song's name as a catalogue may file it.
         */
        val alternates: List<List<String>> = emptyList(),
        /**
         * Every word of the asides that held a version marker, in order: "(Solo Version)" is
         * "solo version" here and only "version" in [versions]. What a catalogue is asked for;
         * [versions] stays what two titles are compared on.
         */
        val versionPhrase: List<String> = versions.toList(),
    ) {
        /** Every name the title goes by, each as one run of letters. */
        val cores: Set<String>
            get() = (listOf(core) + alternates.map { it.joinToString("") }).filter { it.isNotEmpty() }.toSet()
    }

    fun best(candidates: List<Song>, target: Song): Song? = ranked(candidates, target).firstOrNull()

    /** Every candidate that is the same recording, most confident first. */
    fun ranked(candidates: List<Song>, target: Song): List<Song> = candidates
        .mapNotNull { candidate -> score(candidate, target)?.let { candidate to it } }
        .sortedByDescending { it.second }
        .map { it.first }

    /** Whether two rows agree on runtime to within [seconds]. */
    fun withinSeconds(candidate: Song, target: Song, seconds: Int): Boolean {
        val wanted = target.durationMillis().takeIf { it > 0L } ?: return false
        val got = candidate.durationMillis().takeIf { it > 0L } ?: return false
        return abs(wanted - got) <= seconds * 1_000L
    }

    /** What to ask a catalogue for, in the order to ask it. */
    fun queries(target: Song): List<String> {
        val parts = parseTitle(target.title, target.artist)
        val title = (parts.words + parts.versionPhrase).joinToString(" ")
        val artist = primaryArtist(target.artist)
        // The title as given, then each name it also goes by: a K-pop title is often the Korean
        // name with the English one in brackets, and a catalogue may hold either.
        val titles = (listOf(title) + parts.alternates.map { (it + parts.versionPhrase).joinToString(" ") })
            .filter { it.isNotBlank() }
            .distinct()
        return titles.flatMap { name -> if (artist.isBlank()) listOf(name) else listOf("$name $artist", name) }
            .distinct()
    }

    /** The title with the packaging taken off, version markers kept. */
    internal fun searchableTitle(title: String, artist: String = ""): String =
        parseTitle(title, artist).let { (it.words + it.versionPhrase).joinToString(" ") }

    /** The first credited artist — who a catalogue is most likely to file the track under. */
    internal fun primaryArtist(artist: String): String =
        // "STAYC(스테이씨)": the name before the bracket, which is the one a catalogue files.
        artist.lowercase(Locale.ROOT).split(ARTIST_SEPARATOR).firstOrNull()
            ?.replace(BRACKETED, " ")?.substringBefore('(')?.trim()?.replace(Regex("""\s+"""), " ").orEmpty()

    private fun score(candidate: Song, target: Song): Int? {
        val wanted = parseTitle(target.title, target.artist)
        val got = parseTitle(candidate.title, candidate.artist)
        if (wanted.cores.isEmpty() || got.cores.isEmpty()) return null
        if (wanted.cores.none { it in got.cores }) return null
        // Direction matters both ways round: asking for the album cut must not land on the live
        // take, and asking for the live take must not land on the album cut.
        if (wanted.versions != got.versions) return null

        val targetArtists = artistNames(target.artist)
        val candidateArtists = artistNames(candidate.artist)
        if (targetArtists.isNotEmpty() && candidateArtists.isNotEmpty() &&
            targetArtists.none { wanted -> candidateArtists.any { got -> sameArtist(wanted, got) } }
        ) return null

        val wantedDuration = target.durationMillis().takeIf { it > 0L }
        val candidateDuration = candidate.durationMillis().takeIf { it > 0L }
        if (wantedDuration != null && candidateDuration != null &&
            abs(wantedDuration - candidateDuration) > DURATION_TOLERANCE_MS
        ) return null

        val artistScore = when {
            targetArtists.isEmpty() || candidateArtists.isEmpty() -> 0
            targetArtists == candidateArtists -> 30
            else -> 20
        }
        val durationScore = when {
            wantedDuration == null || candidateDuration == null -> 0
            else -> (20 - (abs(wantedDuration - candidateDuration) / 1_000L).toInt()).coerceAtLeast(0)
        }
        return 100 + artistScore + durationScore
    }

    /** A title split into its core words and the qualifiers around them. */
    internal fun parseTitle(raw: String, artist: String = ""): TitleParts {
        val versions = sortedSetOf<String>()
        val phrase = mutableListOf<String>()
        val asides = mutableListOf<List<String>>()
        var text = fold(raw).replace("&", " and ")

        // Bracketed asides, innermost first: (From "Awarapan 2"), [Official Audio], (Live at
        // Wembley).
        repeat(BRACKET_PASSES) {
            if (!BRACKETED.containsMatchIn(text)) return@repeat
            text = BRACKETED.replace(text) { match ->
                classify(match.groupValues[1], versions, phrase)?.let(asides::add)
                " "
            }
        }
        // An unbalanced bracket — a title truncated mid-aside — takes the rest of the line with it
        // rather than leaving half an aside in the core.
        text.indexOfFirst { it == '(' || it == '[' }.takeIf { it >= 0 }?.let { open ->
            classify(text.substring(open), versions, phrase)
            text = text.substring(0, open)
        }
        // Dash- and pipe-separated tails.
        repeat(DASH_PASSES) {
            val dash = DASH.find(text) ?: return@repeat
            val head = text.substring(0, dash.range.first)
            val tail = text.substring(dash.range.last + 1)
            text = if (isArtistName(head, artist)) {
                classify(head, versions, phrase)
                tail
            } else {
                classify(tail, versions, phrase)
                head
            }
        }
        // A feat.
        text = text.replace(FEATURING, " ")

        var words = text.split(WORD_SEPARATOR)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() && it !in JOINING_WORDS }
        // An upload's trailing label, printed without brackets to hang it on.
        while (words.size > 1 && words.last() in TRAILING_NOISE) {
            words = words.dropLast(1)
        }
        // An aside counts as another name only in the other script from the title: brackets in
        // the same script are a subtitle or a credit, not a translation.
        val titleIsLatin = words.joinToString("").isLatin()
        val alternates = asides.filter { it.joinToString("").isLatin() != titleIsLatin }
        return TitleParts(
            words = words,
            core = words.joinToString(""),
            versions = versions,
            alternates = alternates,
            versionPhrase = phrase.distinct(),
        )
    }

    /**
     * Files one dropped segment under [versions], or discards it. Returns its words when it was
     * neither packaging nor a version marker: an aside that may be another name for the title.
     */
    private fun classify(segment: String, versions: MutableSet<String>, phrase: MutableList<String>): List<String>? {
        val words = segment.split(WORD_SEPARATOR)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        if (words.joinToString("") in NEUTRAL_SEGMENTS) return null
        // "Ver." is "Version", so "(English Ver.)" and "(English Version)" are one marker.
        val marks = words.map { if (it == "ver") "version" else it }.filter { it in VERSION_WORDS }
        if (marks.isNotEmpty()) {
            versions += marks
            // Asked for "I (Solo Version)", the catalogues were asked for "i version".
            // A long aside ("Live at Wembley Stadium 2012") only narrows a search: its markers alone.
            phrase += if (words.size <= 3) words.map { if (it == "ver") "version" else it } else marks
            return null
        }
        return words
    }

    /**
     * Lower case, accents folded (Beyoncé and Beyonce are one name), every script kept: Hangul,
     * kana and the rest are letters too, and dropping them left a Korean title with no name at all.
     */
    private fun fold(text: String): String {
        val decomposed = java.text.Normalizer.normalize(text.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        return java.text.Normalizer.normalize(decomposed.replace(MARKS, ""), java.text.Normalizer.Form.NFC)
    }

    private fun String.isLatin(): Boolean = all { it.code < 0x250 }

    private fun isArtistName(text: String, artist: String): Boolean {
        if (artist.isBlank()) return false
        val words = text.split(WORD_SEPARATOR).map { it.replace(NON_ALNUM, "") }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val credited = fold(artist).split(WORD_SEPARATOR)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() }
            .toSet()
        return words.all { it in credited }
    }

    private fun artistNames(value: String): Set<List<String>> {
        val normalized = fold(value).trim()
        if (normalized.isUnknownArtist()) return emptySet()
        return normalized
            // "STAYC(스테이씨)", "IVE (아이브)": the bracketed name is the same act's other name.
            .replace('(', ',').replace(')', ',').replace('[', ',').replace(']', ',')
            .split(ARTIST_SEPARATOR)
            .map { name ->
                val words = name.split(WORD_SEPARATOR)
                    .map { it.replace(NON_ALNUM, "") }
                    .filter { it.isNotEmpty() }
                // Stray letters drop out of a longer name, but a one-letter name is still a name:
                // dropped, an artist called "I" read as no artist at all, the artist check was
                // skipped, and BTS's "봄날" played as someone else's "봄날" by I.
                words.filter { it.length > 1 }.ifEmpty { words }
            }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    private fun String.isUnknownArtist(): Boolean =
        this in setOf("unknown", "unknown artist", "unknown artist(s)")

    private fun sameArtist(first: List<String>, second: List<String>): Boolean =
        containsWords(first, second) || containsWords(second, first)

    private fun containsWords(outer: List<String>, inner: List<String>): Boolean =
        inner.isNotEmpty() && inner.size <= outer.size &&
            (0..outer.size - inner.size).any { start ->
                outer.subList(start, start + inner.size) == inner
            }

    private const val BRACKET_PASSES = 3
    private const val DASH_PASSES = 3

    private val WORD_SEPARATOR = Regex("""[\s.·]+""")
    private val NON_ALNUM = Regex("""[^\p{L}\p{N}]""")
    private val MARKS = Regex("""\p{Mn}+""")
    private val BRACKETED = Regex("""[(\[]([^()\[\]]*)[)\]]""")
    private val DASH = Regex("""\s+[-–—|]+\s+""")
    private val FEATURING = Regex("""\b(feat|ft|featuring|with)\b.*""")
    private val ARTIST_SEPARATOR =
        Regex("""\s*(?:[,&/;·|]|\band\b|\bx\b|\bvs\.?\b|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)\s*""")

    private val VERSION_WORDS = setOf(
        "remix", "remixes", "rmx", "refix", "flip", "bootleg", "mashup", "medley",
        "live", "concert", "unplugged", "acoustic", "instrumental", "karaoke",
        // A stem is not the song: "Vocals Only", "Acapella" and friends carry the right title and
        // the right artist and are not remotely the recording anybody asked for.
        "vocals", "vocal", "acapella", "acappella", "backing", "stems", "stem",
        "cover", "demo", "reprise", "remake", "rework", "extended", "edit",
        "version", "mix", "dub", "vip", "session", "sessions",
        "sped", "slowed", "reverb", "nightcore", "lofi", "orchestral", "symphonic",
        "part", "pt", "chapter",
        // A language version is another recording: asked for "TT", Qobuz answered with
        // "TT (Japanese Ver.)", which played in place of the Korean original.
        "japanese", "english", "korean", "chinese", "mandarin", "spanish", "thai", "jpn", "eng", "kor",
    )

    private val NEUTRAL_SEGMENTS = setOf(
        "albumversion", "originalversion", "originalmix", "singleversion",
        "radioversion", "radioedit", "stereoversion", "monoversion",
        "studioversion", "fullversion", "standardversion", "explicitversion",
        "deluxeversion", "originaltrack",
    )

    private val TRAILING_NOISE = setOf(
        "song", "songs", "video", "audio", "lyrics", "lyric", "lyrical",
        "official", "full", "hd", "hq", "4k", "mp3", "ost", "soundtrack",
    )

    private val JOINING_WORDS = setOf("and")

    private const val DURATION_TOLERANCE_MS = 30_000L
}
