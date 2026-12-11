package com.drivevue.core.metadata.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilenameParserTest {

    private val parser = FilenameParser()

    @Test
    fun `parses roadmap example Dune accurately`() {
        val parsed = parser.parse("Dune.2021.1080p.BluRay.x265.mkv")

        assertEquals("Dune", parsed.title)
        assertEquals(2021, parsed.year)
        assertEquals("1080p", parsed.resolution)
        assertEquals("MKV", parsed.container)
        assertEquals("x265", parsed.codecHint)
    }

    @Test
    fun `parses numeric titles with release years accurately`() {
        val spaceOdyssey = parser.parse("2001.A.Space.Odyssey.1968.2160p.UHD.BluRay.x265.10bit.HDR.mkv")
        assertEquals("2001 A Space Odyssey", spaceOdyssey.title)
        assertEquals(1968, spaceOdyssey.year)
        assertEquals("2160p", spaceOdyssey.resolution)
        assertEquals("MKV", spaceOdyssey.container)
        assertEquals("x265", spaceOdyssey.codecHint)

        val bladeRunner = parser.parse("Blade Runner 2049 (2017) [1080p] [WEBRip] - YTS.mp4")
        assertEquals("Blade Runner 2049", bladeRunner.title)
        assertEquals(2017, bladeRunner.year)
        assertEquals("1080p", bladeRunner.resolution)
        assertEquals("MP4", bladeRunner.container)

        val movie1917 = parser.parse("1917.2019.720p.WEB-DL.H.264-SPARKS.avi")
        assertEquals("1917", movie1917.title)
        assertEquals(2019, movie1917.year)
        assertEquals("720p", movie1917.resolution)
        assertEquals("AVI", movie1917.container)
        assertEquals("H.264", movie1917.codecHint)
    }

    @Test
    fun `keeps numeric single-word title intact when no separate release year exists`() {
        val parsed = parser.parse("1917.1080p.BluRay.HEVC.mkv")
        assertEquals("1917", parsed.title)
        assertNull(parsed.year)
        assertEquals("1080p", parsed.resolution)
        assertEquals("HEVC", parsed.codecHint)
    }

    @Test
    fun `handles underscores, missing year, and 4K tags`() {
        val matrix = parser.parse("The_Matrix_1999_REMASTERED_4K_HEVC.mkv")
        assertEquals("The Matrix", matrix.title)
        assertEquals(1999, matrix.year)
        assertEquals("4K", matrix.resolution)
        assertEquals("HEVC", matrix.codecHint)

        val inception = parser.parse("Inception.1080p.BluRay.x264.mkv")
        assertEquals("Inception", inception.title)
        assertNull(inception.year)
        assertEquals("1080p", inception.resolution)
        assertEquals("x264", inception.codecHint)
    }

    @Test
    fun `handles plain filename without extension or technical tags`() {
        val parsed = parser.parse("Spirited Away (2001)")
        assertEquals("Spirited Away", parsed.title)
        assertEquals(2001, parsed.year)
        assertNull(parsed.resolution)
        assertNull(parsed.container)
        assertNull(parsed.codecHint)
    }
}
