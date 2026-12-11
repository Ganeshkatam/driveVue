package com.drivevue.core.metadata.parser

import java.util.Locale
import javax.inject.Inject

/**
 * Cleans video filenames (e.g. `Dune.2021.1080p.BluRay.x265.mkv`) into normalized movie title,
 * release year, resolution, container format, and codec hint.
 */
class FilenameParser @Inject constructor() {

    fun parse(filename: String): ParsedMediaFilename {
        val trimmed = filename.trim()
        if (trimmed.isEmpty()) {
            return ParsedMediaFilename(
                rawFilename = filename,
                title = ""
            )
        }

        // 1. Extract container from extension
        val lastDot = trimmed.lastIndexOf('.')
        val hasKnownExtension = lastDot > 0 && lastDot < trimmed.length - 1 &&
            trimmed.substring(lastDot + 1).lowercase(Locale.US) in KNOWN_VIDEO_EXTENSIONS

        val container = if (hasKnownExtension) {
            trimmed.substring(lastDot + 1).uppercase(Locale.US)
        } else {
            null
        }
        val baseName = if (hasKnownExtension) trimmed.substring(0, lastDot) else trimmed

        // 2. Extract technical hints from full base name before stripping
        val hintText = baseName.replace('_', ' ')
        val resolution = detectResolution(hintText)
        val codecHint = detectCodecHint(hintText)

        // 3. Normalize multi-part codec/audio tokens before splitting dots
        var working = hintText
            .replace(Regex("(?i)(?<![A-Za-z0-9])H\\.(26[45])(?![A-Za-z0-9])"), "H$1")
            .replace(Regex("(?i)(?<![A-Za-z0-9])DDP?\\s*[57]\\.1(?![A-Za-z0-9])"), "DD51")
            .replace(Regex("(?i)(?<![A-Za-z0-9])[57]\\.1(?![A-Za-z0-9])"), "51CH")
            .replace(Regex("(?i)(?<![A-Za-z0-9])AAC\\.?2\\.0(?![A-Za-z0-9])"), "AAC20")

        // Remove non-year bracketed tags like [1080p], [YTS.MX], [WEBRip]
        working = working.replace(Regex("\\[([^\\]]*)]")) { match ->
            val inner = match.groupValues[1].trim()
            if (inner.matches(YEAR_REGEX)) " $inner " else " "
        }

        // Normalize parenthesized year (2021) -> 2021, remove other parenthesized noise tags
        working = working.replace(Regex("\\(([^)]*)\\)")) { match ->
            val inner = match.groupValues[1].trim()
            if (inner.matches(YEAR_REGEX)) " $inner " else " "
        }

        // Strip trailing release group suffix like -SPARKS, -YIFY, -RARBG
        working = working.replace(Regex("-[A-Za-z0-9]{2,15}$"), "")

        // Replace dots and underscores with spaces; replace isolated dashes with spaces
        working = working
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("\\s+-\\s+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val tokens = working.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) {
            return ParsedMediaFilename(
                rawFilename = filename,
                title = baseName.trim(),
                year = null,
                resolution = resolution,
                container = container,
                codecHint = codecHint
            )
        }

        // 4. Find first noise token index (resolution, source, codec, audio, edition)
        val firstNoiseIndex = tokens.indexOfFirst { token ->
            isNoiseToken(token)
        }.let { if (it == -1) tokens.size else it }

        // 5. Find release year among tokens prior to or at the boundary of noise tags.
        //    Skip index 0 unless there's another year later, so titles like "1917" stay intact.
        val candidateYearIndices = (1 until tokens.size).filter { idx ->
            val yearVal = tokens[idx].toIntOrNull()
            yearVal != null && yearVal in MIN_MOVIE_YEAR..MAX_MOVIE_YEAR && idx <= firstNoiseIndex
        }

        val releaseYearIndex = candidateYearIndices.lastOrNull()
        val year = releaseYearIndex?.let { tokens[it].toIntOrNull() }

        val titleEndIndex = when {
            releaseYearIndex != null -> releaseYearIndex
            else -> firstNoiseIndex
        }.coerceAtLeast(1)

        val rawTitleTokens = tokens.subList(0, titleEndIndex.coerceAtMost(tokens.size))
        val cleanTitle = rawTitleTokens.joinToString(" ").trim().ifEmpty {
            tokens.first()
        }

        return ParsedMediaFilename(
            rawFilename = filename,
            title = cleanTitle,
            year = year,
            resolution = resolution,
            container = container,
            codecHint = codecHint
        )
    }

    private fun detectResolution(text: String): String? {
        return when {
            Regex("(?i)\\b2160p\\b").containsMatchIn(text) -> "2160p"
            Regex("(?i)\\b4k\\b").containsMatchIn(text) -> "4K"
            Regex("(?i)\\buhd\\b").containsMatchIn(text) -> "4K"
            Regex("(?i)\\b1080p\\b").containsMatchIn(text) -> "1080p"
            Regex("(?i)\\b720p\\b").containsMatchIn(text) -> "720p"
            Regex("(?i)\\b480p\\b").containsMatchIn(text) -> "480p"
            else -> null
        }
    }

    private fun detectCodecHint(text: String): String? {
        return when {
            Regex("(?i)\\bx265\\b").containsMatchIn(text) -> "x265"
            Regex("(?i)\\bhevc\\b").containsMatchIn(text) -> "HEVC"
            Regex("(?i)\\bh\\.?265\\b").containsMatchIn(text) -> "H.265"
            Regex("(?i)\\bx264\\b").containsMatchIn(text) -> "x264"
            Regex("(?i)\\bh\\.?264\\b").containsMatchIn(text) -> "H.264"
            Regex("(?i)\\bav1\\b").containsMatchIn(text) -> "AV1"
            Regex("(?i)\\bvp9\\b").containsMatchIn(text) -> "VP9"
            Regex("(?i)\\bxvid\\b").containsMatchIn(text) -> "XviD"
            else -> null
        }
    }

    private fun isNoiseToken(token: String): Boolean {
        val lower = token.lowercase(Locale.US)
        if (lower in NOISE_TOKENS) return true
        if (Regex("^(2160|1080|720|480)[pi]$").matches(lower)) return true
        if (Regex("^(8|10)bit$").matches(lower)) return true
        if (Regex("^ddp?\\d+$").matches(lower)) return true
        return false
    }

    companion object {
        private const val MIN_MOVIE_YEAR = 1900
        private const val MAX_MOVIE_YEAR = 2035
        private val YEAR_REGEX = Regex("^(19\\d{2}|20[0-3]\\d)$")

        private val KNOWN_VIDEO_EXTENSIONS = setOf(
            "mkv", "mp4", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "mpg", "mpeg"
        )

        private val NOISE_TOKENS = setOf(
            // Resolution / Dynamic Range
            "4k", "uhd", "hdr", "hdr10", "hdr10plus", "dv", "dolby", "vision", "sdr", "3d",
            // Sources
            "bluray", "blu-ray", "bdrip", "brrip", "remux", "web", "web-dl", "webdl", "webrip",
            "hdtv", "dvdrip", "hdrip", "cam", "ts", "telecine",
            // Video Codecs
            "x264", "x265", "h264", "h265", "hevc", "avc", "av1", "vp9", "xvid", "divx",
            // Audio
            "aac", "aac20", "ac3", "eac3", "dts", "dts-hd", "truehd", "atmos", "dd51", "51ch", "flac", "mp3",
            // Release Tags
            "proper", "repack", "remastered", "extended", "unrated", "theatrical", "imax",
            "directors", "cut", "dubbed", "subbed", "multi", "dual", "yts", "yify", "rarbg", "sparks"
        )
    }
}
