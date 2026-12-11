package com.drivevue.tv.navigation

sealed interface TvDestination {
    data object Splash : TvDestination
    data object Pairing : TvDestination
    data object Home : TvDestination
    data object Search : TvDestination
    data object Settings : TvDestination
    data class Details(val driveFileId: String) : TvDestination
    data class PlaybackStaging(
        val driveFileId: String,
        val startFromBeginning: Boolean = false
    ) : TvDestination
}
