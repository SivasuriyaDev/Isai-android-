package com.example.data

import com.example.model.AutoPlaylistRule
import com.example.model.Playlist
import com.example.model.Song
import com.example.model.TamilMood
import java.text.Normalizer
import java.util.Locale

object TamilMatching {

    private val HTML_ENTITIES = mapOf(
        "&amp;" to "&",
        "&quot;" to "\"",
        "&#039;" to "'",
        "&#39;" to "'",
        "&apos;" to "'",
        "&lt;" to "<",
        "&gt;" to ">"
    )

    private val TAMIL_VOWELS = mapOf(
        '\u0B85' to "a", '\u0B86' to "aa", '\u0B87' to "i", '\u0B88' to "ii",
        '\u0B89' to "u", '\u0B8A' to "uu", '\u0B8E' to "e", '\u0B8F' to "ee",
        '\u0B90' to "ai", '\u0B92' to "o", '\u0B93' to "oo", '\u0B94' to "au"
    )

    private val TAMIL_CONSONANTS = mapOf(
        '\u0B95' to "k", '\u0B99' to "ng", '\u0B9A' to "ch", '\u0B9C' to "j",
        '\u0B9E' to "nj", '\u0B9F' to "t", '\u0BA3' to "n", '\u0BA4' to "th",
        '\u0BA8' to "n", '\u0BA9' to "n", '\u0BAA' to "p", '\u0BAE' to "m",
        '\u0BAF' to "y", '\u0BB0' to "r", '\u0BB1' to "r", '\u0BB2' to "l",
        '\u0BB3' to "l", '\u0BB4' to "zh", '\u0BB5' to "v", '\u0BB6' to "sh",
        '\u0BB7' to "sh", '\u0BB8' to "s", '\u0BB9' to "h"
    )

    private val TAMIL_VOWEL_SIGNS = mapOf(
        '\u0BBE' to "aa", '\u0BBF' to "i", '\u0BC0' to "ii", '\u0BC1' to "u",
        '\u0BC2' to "uu", '\u0BC6' to "e", '\u0BC7' to "ee", '\u0BC8' to "ai",
        '\u0BCA' to "o", '\u0BCB' to "oo", '\u0BCC' to "au"
    )

    private const val TAMIL_PULLI = '\u0BCD'
    private const val TAMIL_AYTHAM = '\u0B83'

    fun decodeHtmlEntities(input: String): String {
        var out = input
        for ((k, v) in HTML_ENTITIES) {
            out = out.replace(k, v)
        }
        return out.trim()
    }

    fun normalizeTamilUnicode(input: String): String {
        return Normalizer.normalize(input, Normalizer.Form.NFC)
            .replace(Regex("[\u200B-\u200D\uFEFF]"), "")
            .trim()
    }

    fun transliterateTamilToLatin(input: String): String {
        val norm = normalizeTamilUnicode(input)
        val sb = StringBuilder(norm.length * 2)
        var i = 0
        while (i < norm.length) {
            val ch = norm[i]
            val vowel = TAMIL_VOWELS[ch]
            if (vowel != null) {
                sb.append(vowel)
                i++
                continue
            }
            if (ch == TAMIL_AYTHAM) {
                sb.append('k')
                i++
                continue
            }
            val cons = TAMIL_CONSONANTS[ch]
            if (cons != null) {
                val next = if (i + 1 < norm.length) norm[i + 1] else null
                when {
                    next == TAMIL_PULLI -> {
                        sb.append(cons)
                        i += 2
                    }
                    next != null && TAMIL_VOWEL_SIGNS.containsKey(next) -> {
                        sb.append(cons).append(TAMIL_VOWEL_SIGNS[next])
                        i += 2
                    }
                    else -> {
                        sb.append(cons).append('a')
                        i++
                    }
                }
                continue
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private val FROM_PARENS_REGEX = Regex("""\s*\(\s*from\s+[^)]+\)""", RegexOption.IGNORE_CASE)
    private val FROM_BRACKETS_REGEX = Regex("""\s*\[\s*from\s+[^\]]+\]""", RegexOption.IGNORE_CASE)
    private val FROM_DASH_REGEX = Regex("""\s*-\s*from\s+.*$""", RegexOption.IGNORE_CASE)
    private val FEAT_PARENS_REGEX = Regex("""\s*\(\s*(?:feat|ft|with)\.?\s+[^)]+\)""", RegexOption.IGNORE_CASE)
    private val FEAT_BRACKETS_REGEX = Regex("""\s*\[\s*(?:feat|ft|with)\.?\s+[^\]]+\]""", RegexOption.IGNORE_CASE)
    private val SOUNDTRACK_DASH_REGEX = Regex("""\s*-\s*(?:original motion picture soundtrack|soundtrack|tamil|telugu|malayalam|kannada|hindi|english|single|from the .*)$""", RegexOption.IGNORE_CASE)

    fun cleanSpotifyTrackTitle(title: String): String {
        return decodeHtmlEntities(title)
            .replace('\u00A0', ' ')
            .replace(FROM_PARENS_REGEX, "")
            .replace(FROM_BRACKETS_REGEX, "")
            .replace(FROM_DASH_REGEX, "")
            .replace(FEAT_PARENS_REGEX, "")
            .replace(FEAT_BRACKETS_REGEX, "")
            .replace(SOUNDTRACK_DASH_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun cleanBaseTrackTitle(title: String): String {
        return cleanSpotifyTrackTitle(title)
            .replace(Regex("""\s*\(\s*(?:tamil|telugu|hindi|malayalam|kannada|english|original motion picture soundtrack|soundtrack|single|film version|male|female|duet|title track|the [^)]*song|remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|radio edit|album version|single version|extended mix|bonus track|mono|stereo)\s*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*(?:male|female|duet|title track|the couple song|original|radio edit|album version|single version|extended mix|bonus track|remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|mono|stereo)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+[^\x00-\x7F]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private val EXTRACT_FROM_PARENS_REGEX = Regex("""\(\s*from\s+["'“”]?([^)"'“”]+)["'“”]?\s*\)""", RegexOption.IGNORE_CASE)
    private val EXTRACT_FROM_BRACKETS_REGEX = Regex("""\[\s*from\s+["'“”]?([^\]"'“”]+)["'“”]?\s*\]""", RegexOption.IGNORE_CASE)
    private val EXTRACT_FROM_DASH_REGEX = Regex("""-\s*from\s+["'“”]?([^"'“”]+)["'“”]?\s*$""", RegexOption.IGNORE_CASE)

    fun extractFromAlbum(title: String): String {
        val decoded = decodeHtmlEntities(title).replace('\u00A0', ' ')
        val raw = EXTRACT_FROM_PARENS_REGEX.find(decoded)?.groupValues?.getOrNull(1)
            ?: EXTRACT_FROM_BRACKETS_REGEX.find(decoded)?.groupValues?.getOrNull(1)
            ?: EXTRACT_FROM_DASH_REGEX.find(decoded)?.groupValues?.getOrNull(1)
            ?: ""
        return raw.trim()
            .removePrefix("\"").removeSuffix("\"")
            .removePrefix("'").removeSuffix("'")
            .trim()
    }

    fun isPreviewAudioUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.trim().lowercase(Locale.US)
        return lower.contains("p.scdn.co/mp3-preview") ||
            lower.contains("audio-ssl.itunes.apple.com") ||
            lower.contains("mzstatic.com") ||
            lower.contains("://preview.") ||
            lower.endsWith("_p.mp4")
    }

    private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val EXPLICIT_LANG_TAG_REGEX = Regex(
        """(?:\(|\[|-\s*)\s*(tamil|malayalam|telugu|kannada|hindi|english|punjabi|bengali|marathi)(?:\s+(?:version|dub|song|ost|mix))?\s*(?:\)|\]|$)""",
        RegexOption.IGNORE_CASE
    )

    fun extractExplicitLanguageTag(title: String?): String? {
        if (title.isNullOrBlank()) return null
        return EXPLICIT_LANG_TAG_REGEX.find(decodeHtmlEntities(title))
            ?.groupValues?.getOrNull(1)
            ?.trim()
            ?.lowercase(Locale.US)
    }

    fun normalizeTransliteratedText(input: String): String {
        val asciiReady = Normalizer.normalize(transliterateTamilToLatin(input), Normalizer.Form.NFD)
            .replace(COMBINING_MARKS_REGEX, "")
        val latin = asciiReady
            .lowercase(Locale.US)
            .replace("&", " and ")
            .replace(FROM_PARENS_REGEX, " ")
            .replace(FROM_BRACKETS_REGEX, " ")
            .replace(FROM_DASH_REGEX, " ")
            .replace(FEAT_PARENS_REGEX, " ")
            .replace(FEAT_BRACKETS_REGEX, " ")
            .replace(SOUNDTRACK_DASH_REGEX, " ")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (latin.isEmpty()) return ""

        return latin
            .replace("aa", "a")
            .replace("ee", "i")
            .replace("ii", "i")
            .replace("oo", "u")
            .replace("uu", "u")
            .replace("zh", "l")
            .replace("th", "t")
            .replace("dh", "t")
            .replace("bh", "b")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("ph", "p")
            .replace("sh", "s")
            .replace("ch", "c")
            .replace("ck", "k")
            .replace("w", "v")
            .replace(Regex("([a-z])\\1+"), "$1")
    }

    fun classifyTamilMood(
        title: String,
        album: String = "",
        artist: String = "",
        composer: String = "",
        year: String = ""
    ): TamilMood {
        val text = "$title $album $artist $composer".lowercase(Locale.US)
        val yearNum = year.toIntOrNull() ?: 0

        if (Regex("""(hukum|badass|bloody|bgm|theme|mass|rolex|neruppu|surviva|vikram title|leo das|beast|vikram|leo|jailer|master|theri|mersal|kabali|kgf)""").containsMatchIn(text)) {
            return TamilMood.MASS
        }
        if (Regex("""(kuthu|dappankuthu|aathichudi|vaathi|arabic|pathala|kaavaalaa|naa ready|whistle|rowdy|verithanam|aaluma|selfie|jimikki|kattu|jorthaale|local|celebration|party|dance|manasilaayo|golden sparrow)""").containsMatchIn(text)) {
            return TamilMood.KUTHU
        }
        if (Regex("""(kadhal|kaadhal|ennavale|munbe|nenjukkul|vaseegara|uyire|poongatrile|hosanna|anbe|kannathil|poove|mazhai|melody|unplugged|love|nee partha|kannamma|ilaiyaraaja|yuvan|harris|minnale)""").containsMatchIn(text)) {
            return if (yearNum in 1..2010) TamilMood.RETRO else TamilMood.MELODY
        }
        if (yearNum in 1..2010) {
            return TamilMood.RETRO
        }
        if (Regex("""(kadavul|amman|murugan|vinayagar|sivan|devotional|bakthi)""").containsMatchIn(text)) {
            return TamilMood.DEVOTIONAL
        }
        return TamilMood.ROMANTIC
    }

    fun matchesEra(yearStr: String, era: String): Boolean {
        if (era.isBlank() || era == "all") return true
        val year = yearStr.toIntOrNull() ?: return false
        return when (era) {
            "latest" -> year >= 2021
            "2010s" -> year in 2011..2020
            "2000s" -> year in 2000..2010
            "90s" -> year < 2000
            else -> true
        }
    }

    fun deduplicateSongs(songs: List<Song>): List<Song> {
        val indexByKey = HashMap<String, Int>()
        val unique = ArrayList<Song>(songs.size)
        for (song in songs) {
            val baseNorm = normalizeTransliteratedText(cleanBaseTrackTitle(song.title))
                .replace(" ", "")
            val fallbackRaw = cleanSpotifyTrackTitle(song.title)
                .lowercase(Locale.US)
                .replace(Regex("[^\\p{L}\\p{N}]"), "")
            val titleKey = baseNorm.ifBlank { fallbackRaw }.ifBlank { song.id.lowercase(Locale.US) }
            val primaryArtist = normalizeTransliteratedText(
                song.artist.split(Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\|", RegexOption.IGNORE_CASE))
                    .firstOrNull().orEmpty().ifBlank { song.composer }
            ).replace(" ", "")
            val key = "$titleKey::$primaryArtist"
            val existingIdx = indexByKey[key]
            if (existingIdx == null) {
                indexByKey[key] = unique.size
                unique.add(song)
            } else {
                val existing = unique[existingIdx]
                val songHasValidStream = song.streamUrl.isNotBlank() && !song.isPreview && !isPreviewAudioUrl(song.streamUrl)
                val existingHasValidStream = existing.streamUrl.isNotBlank() && !existing.isPreview && !isPreviewAudioUrl(existing.streamUrl)
                val betterStream = songHasValidStream && !existingHasValidStream
                val betterTitle = existing.title.contains("(from ", ignoreCase = true) &&
                    !song.title.contains("(from ", ignoreCase = true)
                val bestArt = preferTrackArtwork(existing.imageUrl, song.imageUrl)
                val mergedSpotifyId = existing.spotifyTrackId ?: song.spotifyTrackId
                val mergedSpotifyUrl = existing.spotifyUrl ?: song.spotifyUrl
                val mergedYtId = existing.youtubeTrackId ?: song.youtubeTrackId
                val mergedYtUrl = existing.youtubeUrl ?: song.youtubeUrl
                if (betterStream || betterTitle) {
                    unique[existingIdx] = song.copy(
                        imageUrl = bestArt,
                        streamUrl = if (songHasValidStream) song.streamUrl else existing.streamUrl,
                        bitrateLabel = if (songHasValidStream) (song.bitrateLabel ?: existing.bitrateLabel) else existing.bitrateLabel,
                        sourceType = if (songHasValidStream) song.sourceType else existing.sourceType,
                        sourceLabel = if (songHasValidStream) song.sourceLabel else existing.sourceLabel,
                        spotifyTrackId = mergedSpotifyId,
                        spotifyUrl = mergedSpotifyUrl,
                        youtubeTrackId = mergedYtId,
                        youtubeUrl = mergedYtUrl
                    )
                } else if (bestArt != existing.imageUrl ||
                    (existing.durationSec <= 0 && song.durationSec > 0) ||
                    (existing.spotifyTrackId == null && mergedSpotifyId != null) ||
                    (existing.youtubeTrackId == null && mergedYtId != null)
                ) {
                    unique[existingIdx] = existing.copy(
                        imageUrl = bestArt,
                        durationSec = if (existing.durationSec > 0) existing.durationSec else song.durationSec,
                        spotifyTrackId = mergedSpotifyId,
                        spotifyUrl = mergedSpotifyUrl,
                        youtubeTrackId = mergedYtId,
                        youtubeUrl = mergedYtUrl
                    )
                }
            }
        }
        return unique
    }

    fun isGenericArtwork(url: String?): Boolean {
        if (url.isNullOrBlank()) return true
        val trimmed = url.trim().lowercase(Locale.US)
        if (trimmed.startsWith("android.resource://")) return true
        if (trimmed.contains("pickasso.spotifycdn.com/")) return true
        if (trimmed.contains("mosaic.scdn.co/")) return true
        if ((trimmed.contains("scdn.co/image/") || trimmed.contains("spotifycdn.com/image/")) &&
            Regex("""/ab67706[fc]""", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)
        ) {
            return true
        }
        return false
    }

    fun preferTrackArtwork(
        existingUrl: String?,
        candidateUrl: String?,
        fallbackCoverUrl: String? = null
    ): String {
        val existing = existingUrl?.trim().orEmpty()
        val candidate = candidateUrl?.trim().orEmpty()
        val fallback = fallbackCoverUrl?.trim().orEmpty()
        val existingIsFallback = existing.isBlank() ||
            isGenericArtwork(existing) ||
            (fallback.isNotBlank() && existing == fallback)
        if (candidate.isNotBlank() && !isGenericArtwork(candidate) && (fallback.isBlank() || candidate != fallback)) {
            if (existingIsFallback) {
                return candidate
            }
        }
        return existing.ifBlank { candidate }
    }

    fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatDurationMs(ms: Long): String {
        return formatDuration((ms.coerceAtLeast(0L) / 1000L).toInt())
    }

    fun formatTotalPlaylistDuration(songs: List<Song>): String {
        val totalSec = songs.sumOf { it.durationSec.coerceAtLeast(0) }
        if (totalSec <= 0) return "0 min"
        val totalMins = (totalSec + 30) / 60
        if (totalMins < 60) return "${totalMins.coerceAtLeast(1)} min"
        val hrs = totalMins / 60
        val rem = totalMins % 60
        return if (rem > 0) "$hrs hr $rem min" else "$hrs hr"
    }

    fun buildAutoPlaylist(
        id: String,
        name: String,
        description: String,
        coverUrl: String? = null,
        accentColor: Long = 0xFF1DB954L,
        rule: AutoPlaylistRule,
        pool: List<Song>
    ): Playlist {
        val limit = rule.limit.coerceIn(5, 100)
        val composerFilter = rule.composer?.trim()?.lowercase(Locale.US).orEmpty()
        val queryFilter = rule.query?.trim()?.lowercase(Locale.US).orEmpty()

        val filtered = deduplicateSongs(pool).filter { song ->
            if (!song.language.equals("tamil", ignoreCase = true)) return@filter false
            if (rule.mood != "all" && !song.mood.id.equals(rule.mood, ignoreCase = true)) {
                return@filter false
            }
            if (composerFilter.isNotBlank()) {
                val hay = "${song.composer} ${song.artist}".lowercase(Locale.US)
                if (!hay.contains(composerFilter)) return@filter false
            }
            if (!matchesEra(song.year, rule.era)) return@filter false
            if (queryFilter.isNotBlank()) {
                val hay = "${song.title} ${song.artist} ${song.album} ${song.composer}".lowercase(Locale.US)
                if (!hay.contains(queryFilter)) return@filter false
            }
            true
        }.take(limit)

        val finalSongs = if (filtered.isNotEmpty()) filtered else deduplicateSongs(pool).take(limit)
        return Playlist(
            id = id,
            name = name,
            description = description,
            coverUrl = coverUrl ?: finalSongs.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl,
            accentColor = accentColor,
            isAuto = true,
            autoRule = rule,
            songs = finalSongs
        )
    }

    fun generateM3UPlaylist(playlistName: String, songs: List<Song>): String {
        val sb = StringBuilder("#EXTM3U\n#PLAYLIST:").append(playlistName).append('\n')
        for (song in songs) {
            val dur = song.durationSec.coerceAtLeast(0)
            val entryRef = song.streamUrl.ifBlank { song.spotifyUrl.orEmpty() }
            if (entryRef.isBlank()) continue
            sb.append("#EXTINF:").append(dur).append(',').append(song.artist).append(" - ").append(song.title).append('\n')
            sb.append(entryRef).append('\n')
        }
        return sb.toString()
    }
}
