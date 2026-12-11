package com.drivevue.core.metadata.parser

/**
 * Structured metadata extracted from a raw Google Drive video filename.
 */
data class ParsedMediaFilename(
    val rawFilename: String,
    val title: String,
    val year: Int? = null,
    val resolution: String? = null,
    val container: String? = null,
    val codecHint: String? = null
)
