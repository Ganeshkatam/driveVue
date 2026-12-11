package com.drivevue.feature.playback.data

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import com.drivevue.feature.playback.domain.model.MediaTrackOption
import java.util.Locale

data class ExtractedTracks(
    val audioTracks: List<MediaTrackOption>,
    val subtitleTracks: List<MediaTrackOption>,
    val subtitlesDisabled: Boolean
)

object Media3TrackMapper {

    fun extractTracks(tracks: Tracks): ExtractedTracks {
        val audio = mutableListOf<MediaTrackOption>()
        val subtitles = mutableListOf<MediaTrackOption>()
        var anySubtitleSelected = false

        tracks.groups.forEachIndexed { groupIndex, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        audio += MediaTrackOption(
                            id = "audio_${groupIndex}_$trackIndex",
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                            label = formatTrackLabel(
                                format = format,
                                fallbackPrefix = "Audio",
                                trackNumber = audio.size + 1
                            ),
                            language = format.language,
                            mimeType = format.sampleMimeType,
                            channelCount = format.channelCount,
                            isSelected = group.isTrackSelected(trackIndex),
                            isSupported = group.isTrackSupported(trackIndex)
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val selected = group.isTrackSelected(trackIndex)
                        if (selected) anySubtitleSelected = true
                        subtitles += MediaTrackOption(
                            id = "sub_${groupIndex}_$trackIndex",
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                            label = formatTrackLabel(
                                format = format,
                                fallbackPrefix = "Subtitle",
                                trackNumber = subtitles.size + 1
                            ),
                            language = format.language,
                            mimeType = format.sampleMimeType,
                            channelCount = 0,
                            isSelected = selected,
                            isSupported = group.isTrackSupported(trackIndex)
                        )
                    }
                }
            }
        }

        return ExtractedTracks(
            audioTracks = audio,
            subtitleTracks = subtitles,
            subtitlesDisabled = !anySubtitleSelected
        )
    }

    internal fun formatTrackLabel(
        format: Format,
        fallbackPrefix: String,
        trackNumber: Int
    ): String {
        val parts = mutableListOf<String>()

        val displayLanguage = format.language
            ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
            ?.let { code ->
                val locale = Locale.forLanguageTag(code)
                locale.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() } ?: code.uppercase(Locale.US)
            }

        val customLabel = format.label?.trim()?.takeIf { it.isNotEmpty() }

        when {
            customLabel != null && displayLanguage != null && !customLabel.contains(displayLanguage, ignoreCase = true) -> {
                parts += "$displayLanguage ($customLabel)"
            }
            customLabel != null -> parts += customLabel
            displayLanguage != null -> parts += displayLanguage
            else -> parts += "$fallbackPrefix $trackNumber"
        }

        codecFriendlyName(format.sampleMimeType)?.let { parts += it }

        if (format.channelCount > 0) {
            val channels = when (format.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> "${format.channelCount}ch"
            }
            parts += channels
        }

        return parts.joinToString(" • ")
    }

    private fun codecFriendlyName(mimeType: String?): String? {
        return when (mimeType?.lowercase(Locale.US)) {
            "audio/mp4a-latm" -> "AAC"
            "audio/ac3" -> "AC-3"
            "audio/eac3", "audio/eac3-joc" -> "E-AC-3"
            "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/flac" -> "FLAC"
            "text/x-ssa", "text/x-ass" -> "ASS/SSA"
            "application/x-subrip" -> "SRT"
            "text/vtt" -> "VTT"
            "application/pgs" -> "PGS"
            else -> null
        }
    }
}
