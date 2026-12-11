package com.drivevue.core.metadata.matcher

import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.parser.ParsedMediaFilename
import com.drivevue.core.network.tmdb.model.TmdbMovieSummaryDto
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Scores TMDB search candidates against a parsed filename using title similarity,
 * release year proximity, and popularity tiebreakers.
 */
class TmdbMatcher @Inject constructor() {

    data class MatchDecision(
        val status: MatchStatus,
        val bestCandidate: TmdbMovieCandidate?,
        val rankedCandidates: List<TmdbMovieCandidate>
    )

    fun evaluate(
        parsed: ParsedMediaFilename,
        candidates: List<TmdbMovieSummaryDto>
    ): MatchDecision {
        if (candidates.isEmpty() || parsed.title.isBlank()) {
            return MatchDecision(
                status = MatchStatus.UNMATCHED,
                bestCandidate = null,
                rankedCandidates = emptyList()
            )
        }

        val scored = candidates.map { dto ->
            val candidateYear = extractReleaseYear(dto.releaseDate)
            val confidence = scoreCandidate(parsed, dto, candidateYear)
            val rawGenres: List<Int>? = dto.genreIds

            TmdbMovieCandidate(
                tmdbId = dto.id,
                title = dto.title,
                originalTitle = dto.originalTitle,
                overview = dto.overview,
                releaseDate = dto.releaseDate,
                releaseYear = candidateYear,
                posterPath = dto.posterPath,
                backdropPath = dto.backdropPath,
                genreIds = rawGenres.orEmpty(),
                voteAverage = dto.voteAverage,
                popularity = dto.popularity,
                confidence = confidence
            )
        }.sortedByDescending { it.confidence }

        val best = scored.firstOrNull()
        val status = when {
            best == null || best.confidence < LOW_CONFIDENCE_THRESHOLD -> MatchStatus.UNMATCHED
            best.confidence >= MATCHED_THRESHOLD -> MatchStatus.MATCHED
            else -> MatchStatus.LOW_CONFIDENCE
        }

        return MatchDecision(
            status = status,
            bestCandidate = if (status == MatchStatus.UNMATCHED) null else best,
            rankedCandidates = scored
        )
    }

    internal fun scoreCandidate(
        parsed: ParsedMediaFilename,
        candidate: TmdbMovieSummaryDto,
        candidateYear: Int?
    ): Double {
        val normQuery = normalizeTitle(parsed.title)
        val normTitle = normalizeTitle(candidate.title)
        val normOriginal = candidate.originalTitle?.let { normalizeTitle(it) }

        val titleSimilarity = max(
            computeTitleSimilarity(normQuery, normTitle),
            normOriginal?.let { computeTitleSimilarity(normQuery, it) } ?: 0.0
        )

        var score = titleSimilarity * 0.75

        if (parsed.year != null && candidateYear != null) {
            val yearDiff = abs(parsed.year - candidateYear)
            score += when {
                yearDiff == 0 -> 0.25
                yearDiff == 1 -> 0.12
                yearDiff == 2 -> -0.05
                else -> -0.30
            }
        } else {
            if (titleSimilarity >= 0.98) {
                score += 0.15
            }
            val popularity = candidate.popularity ?: 0.0
            if (popularity > 0.0) {
                score += min(0.08, ln(1.0 + popularity) / 60.0)
            }
        }

        return score.coerceIn(0.0, 1.0)
    }

    internal fun normalizeTitle(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val withoutAccents = ACCENT_REGEX.replace(decomposed, "")
        return withoutAccents
            .lowercase(Locale.US)
            .replace("&", " and ")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun computeTitleSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val maxLen = max(a.length, b.length)
        val dist = levenshteinDistance(a, b)
        val levenshteinSim = 1.0 - (dist.toDouble() / maxLen.toDouble())

        val tokensA = a.split(' ').filter { it.isNotEmpty() }.toSet()
        val tokensB = b.split(' ').filter { it.isNotEmpty() }.toSet()
        val intersection = tokensA.intersect(tokensB).size
        val union = tokensA.union(tokensB).size
        val jaccardSim = if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()

        return (levenshteinSim * 0.65) + (jaccardSim * 0.35)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prevDiag = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(
                    min(dp[j] + 1, dp[j - 1] + 1),
                    prevDiag + cost
                )
                prevDiag = temp
            }
        }
        return dp[b.length]
    }

    internal fun extractReleaseYear(releaseDate: String?): Int? {
        val trimmed = releaseDate?.trim() ?: return null
        if (trimmed.length < 4) return null
        return trimmed.substring(0, 4).toIntOrNull()
    }

    companion object {
        const val MATCHED_THRESHOLD = 0.75
        const val LOW_CONFIDENCE_THRESHOLD = 0.45

        private val ACCENT_REGEX = Regex("\\p{M}+")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}
