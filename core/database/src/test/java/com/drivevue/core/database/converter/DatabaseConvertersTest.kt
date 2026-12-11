package com.drivevue.core.database.converter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseConvertersTest {

    private val converters = DatabaseConverters()

    @Test
    fun `roundtrip non-empty parent list preserves order and entries`() {
        val parents = listOf("folder_root", "shared_drive_parent_123")
        val encoded = converters.fromStringList(parents)
        val decoded = converters.toStringList(encoded)
        assertEquals(parents, decoded)
    }

    @Test
    fun `empty and null string lists convert safely`() {
        assertEquals("[]", converters.fromStringList(emptyList()))
        assertEquals("[]", converters.fromStringList(null))
        assertTrue(converters.toStringList(null).isEmpty())
        assertTrue(converters.toStringList("").isEmpty())
        assertTrue(converters.toStringList("corrupted_json").isEmpty())
    }

    @Test
    fun `roundtrip genre integer list preserves ids and handles malformed json`() {
        val genreIds = listOf(28, 878, 12)
        val encoded = converters.fromIntList(genreIds)
        val decoded = converters.toIntList(encoded)
        assertEquals(genreIds, decoded)

        assertEquals("[]", converters.fromIntList(emptyList()))
        assertEquals("[]", converters.fromIntList(null))
        assertTrue(converters.toIntList(null).isEmpty())
        assertTrue(converters.toIntList("not_json").isEmpty())
    }
}
