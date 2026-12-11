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
    fun `empty and null lists convert safely`() {
        assertEquals("[]", converters.fromStringList(emptyList()))
        assertEquals("[]", converters.fromStringList(null))
        assertTrue(converters.toStringList(null).isEmpty())
        assertTrue(converters.toStringList("").isEmpty())
        assertTrue(converters.toStringList("corrupted_json").isEmpty())
    }
}
