package com.drivevue.core.metadata.matcher

import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.parser.ParsedMediaFilename
import com.drivevue.core.network.tmdb.model.TmdbMovieSummaryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbMatcherTest {

    private val matcher = TmdbMatcher()

    @Test
    fun `exact title and year returns MATCHED with near-1 confidence`() {
        val parsed = ParsedMediaFilename("Dune.2021.mkv", "Dune", year = 2021)
        val candidates = listOf(
            TmdbMovieSummaryDto(id = 841, title = "Dune", releaseDate = "1984-12-14", popularity = 40.0),
            TmdbMovieSummaryDto(id = 438631, title = "Dune", releaseDate = "2021-09-15", popularity = 120.0)
        )

        val decision = matcher.evaluate(parsed, candidates)
        assertEquals(MatchStatus.MATCHED, decision.status)
        assertEquals(438631, decision.bestCandidate?.tmdbId)
        assertTrue(decision.bestCandidate!!.confidence >= 0.99)
    }

    @Test
    fun `off-by-one release year still produces confident MATCHED`() {
        val parsed = ParsedMediaFilename("Movie.2020.mkv", "The Father", year = 2020)
        val candidates = listOf(
            TmdbMovieSummaryDto(id = 600354, title = "The Father", releaseDate = "2021-02-26", popularity = 30.0)
        )

        val decision = matcher.evaluate(parsed, candidates)
        assertEquals(MatchStatus.MATCHED, decision.status)
        assertTrue(decision.bestCandidate!!.confidence >= TmdbMatcher.MATCHED_THRESHOLD)
    }

    @Test
    fun `large year mismatch lowers confidence out of automatic MATCHED`() {
        val parsed = ParsedMediaFilename("Dune.2021.mkv", "Dune", year = 2021)
        val candidates = listOf(
            TmdbMovieSummaryDto(id = 841, title = "Dune", releaseDate = "1984-12-14", popularity = 40.0)
        )

        val decision = matcher.evaluate(parsed, candidates)
        assertEquals(MatchStatus.LOW_CONFIDENCE, decision.status)
        assertTrue(decision.bestCandidate!!.confidence < TmdbMatcher.MATCHED_THRESHOLD)
    }

    @Test
    fun `normalizes accents and ampersands when matching titles without year`() {
        val parsed = ParsedMediaFilename("Amelie.1080p.mkv", "Amelie", year = null)
        val candidates = listOf(
            TmdbMovieSummaryDto(
                id = 194,
                title = "Amélie",
                originalTitle = "Le Fabuleux Destin d'Amélie Poulain",
                releaseDate = "2001-04-25",
                popularity = 60.0
            )
        )

        val decision = matcher.evaluate(parsed, candidates)
        assertEquals(MatchStatus.MATCHED, decision.status)
        assertEquals(194, decision.bestCandidate?.tmdbId)
    }

    @Test
    fun `empty candidates or completely unrelated results produce UNMATCHED`() {
        val parsed = ParsedMediaFilename("HomeVideo.mkv", "HomeVideo", year = 2023)
        assertEquals(MatchStatus.UNMATCHED, matcher.evaluate(parsed, emptyList()).status)
        assertNull(matcher.evaluate(parsed, emptyList()).bestCandidate)

        val unrelated = listOf(
            TmdbMovieSummaryDto(id = 1, title = "Completely Different Title", releaseDate = "1995-01-01")
        )
        val decision = matcher.evaluate(parsed, unrelated)
        assertEquals(MatchStatus.UNMATCHED, decision.status)
        assertNull(decision.bestCandidate)
        assertNotNull(decision.rankedCandidates)
    }
}
