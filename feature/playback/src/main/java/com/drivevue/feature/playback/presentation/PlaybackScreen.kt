package com.drivevue.feature.playback.presentation

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.drivevue.core.ui.components.TvActionButton
import com.drivevue.core.ui.components.TvButtonStyle
import com.drivevue.core.ui.components.TvMetaBadge
import com.drivevue.core.ui.theme.DriveVueAmber
import com.drivevue.core.ui.theme.DriveVueCardBg
import com.drivevue.core.ui.theme.DriveVueCardBorder
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueFocusRing
import com.drivevue.core.ui.theme.DriveVueGreen
import com.drivevue.core.ui.theme.DriveVueRedAccent
import com.drivevue.core.ui.theme.DriveVueSurfaceElevated
import com.drivevue.core.ui.theme.DriveVueTextMuted
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary
import com.drivevue.feature.playback.domain.model.PlaybackGuidanceError
import com.drivevue.feature.playback.domain.model.PlaybackPanel
import com.drivevue.feature.playback.domain.model.PlaybackUiState
import kotlinx.coroutines.delay
import java.util.Locale

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlaybackScreen(
    state: PlaybackUiState,
    player: Player?,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSelectAudioTrack: (groupIndex: Int, trackIndex: Int) -> Unit,
    onSelectSubtitleTrack: (groupIndex: Int, trackIndex: Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onTogglePanel: (PlaybackPanel) -> Unit,
    onClosePanel: () -> Unit,
    onShowHud: () -> Unit,
    onHideHud: () -> Unit,
    onRetry: () -> Unit,
    onReplay: () -> Unit,
    onReconnectAccount: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playPauseFocus = remember { FocusRequester() }
    val errorPrimaryFocus = remember { FocusRequester() }

    // Auto-hide HUD after 5 seconds when actively playing without a modal panel open
    LaunchedEffect(state.isHudVisible, state.isPlaying, state.activePanel, state.currentPositionMs / 5_000L) {
        if (state.isHudVisible && state.isPlaying && state.activePanel == PlaybackPanel.NONE && state.error == null && !state.isEnded) {
            delay(5_000L)
            onHideHud()
        }
    }

    LaunchedEffect(state.isHudVisible, state.error, state.isEnded) {
        if (state.error != null) {
            runCatching { errorPrimaryFocus.requestFocus() }
        } else if (state.isHudVisible && state.activePanel == PlaybackPanel.NONE) {
            runCatching { playPauseFocus.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (keyEvent.key) {
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                        onTogglePlayPause()
                        true
                    }
                    Key.MediaFastForward -> {
                        onSeekForward()
                        true
                    }
                    Key.MediaRewind -> {
                        onSeekBackward()
                        true
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        if (!state.isHudVisible && state.error == null && !state.isEnded) {
                            onShowHud()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionLeft -> {
                        if (!state.isHudVisible && state.error == null && !state.isEnded) {
                            onSeekBackward()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionRight -> {
                        if (!state.isHudVisible && state.error == null && !state.isEnded) {
                            onSeekForward()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!state.isHudVisible && state.error == null && !state.isEnded) {
                            onShowHud()
                            true
                        } else {
                            false
                        }
                    }
                    Key.Back, Key.Escape -> {
                        if (state.activePanel != PlaybackPanel.NONE) {
                            onClosePanel()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .testTag("playback_screen")
    ) {
        // Video surface + built-in Media3 SubtitleView (native controller disabled in favor of Compose TV HUD)
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.player = player
                    }
                },
                update = { playerView ->
                    if (playerView.player !== player) {
                        playerView.player = player
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Buffering spinner when stream is loading or seeking
        if ((state.isLoading || state.isBuffering) && state.error == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("playback_buffering"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = DriveVueRedAccent)
                    Text(
                        text = if (state.resumedFromMs != null && state.isLoading) {
                            "Resuming from ${formatPlaybackTime(state.resumedFromMs)}..."
                        } else {
                            "Streaming from Google Drive..."
                        },
                        color = DriveVueTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // TV HUD Controls
        AnimatedVisibility(
            visible = state.isHudVisible && state.error == null && !state.isEnded,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PlaybackHudOverlay(
                state = state,
                playPauseFocus = playPauseFocus,
                onBackClick = onBackClick,
                onTogglePlayPause = onTogglePlayPause,
                onSeekBackward = onSeekBackward,
                onSeekForward = onSeekForward,
                onTogglePanel = onTogglePanel
            )
        }

        // Track & Speed Selector Panel
        AnimatedVisibility(
            visible = state.activePanel != PlaybackPanel.NONE && state.error == null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TrackAndSpeedPanelOverlay(
                state = state,
                onSetSpeed = onSetSpeed,
                onSelectAudioTrack = onSelectAudioTrack,
                onSelectSubtitleTrack = onSelectSubtitleTrack,
                onDisableSubtitles = onDisableSubtitles,
                onClose = onClosePanel
            )
        }

        // Completion Screen
        if (state.isEnded && state.error == null) {
            PlaybackEndedOverlay(
                title = state.title,
                onReplay = onReplay,
                onBackClick = onBackClick
            )
        }

        // Error Guidance Screen
        state.error?.let { guidance ->
            PlaybackErrorOverlay(
                error = guidance,
                primaryFocus = errorPrimaryFocus,
                onRetry = onRetry,
                onReconnectAccount = onReconnectAccount,
                onBackClick = onBackClick
            )
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackHudOverlay(
    state: PlaybackUiState,
    playPauseFocus: FocusRequester,
    onBackClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePanel: (PlaybackPanel) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("playback_hud")
    ) {
        // Top gradient + Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xD908090C), Color.Transparent)
                    )
                )
                .padding(horizontal = 48.dp, vertical = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TvActionButton(
                    text = "Back",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBackClick,
                    modifier = Modifier.testTag("playback_back_btn")
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = state.title,
                        color = DriveVueTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.resolution?.let { TvMetaBadge(text = it) }
                        state.container?.let { TvMetaBadge(text = it) }
                        state.codecHint?.let { TvMetaBadge(text = it) }
                        state.resumedFromMs?.let {
                            TvMetaBadge(
                                text = "Resumed ${formatPlaybackTime(it)}",
                                containerColor = Color(0xCC162B1D),
                                contentColor = DriveVueGreen
                            )
                        }
                    }
                }
            }
        }

        // Bottom gradient + Transport Controls & Tracks
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xEE08090C))
                    )
                )
                .padding(horizontal = 48.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Timeline Progress
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = DriveVueRedAccent,
                    trackColor = Color(0x44FFFFFF)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatPlaybackTime(state.currentPositionMs),
                        color = DriveVueTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = formatPlaybackTime(state.durationMs),
                        color = DriveVueTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Action Buttons
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TvActionButton(
                    text = "-10s",
                    icon = Icons.Default.Replay10,
                    onClick = onSeekBackward,
                    modifier = Modifier.testTag("playback_rewind_btn")
                )

                TvActionButton(
                    text = if (state.isPlaying) "Pause" else "Play",
                    icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    style = TvButtonStyle.PRIMARY,
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .focusRequester(playPauseFocus)
                        .testTag("playback_play_pause_btn")
                )

                TvActionButton(
                    text = "+10s",
                    icon = Icons.Default.Forward10,
                    onClick = onSeekForward,
                    modifier = Modifier.testTag("playback_forward_btn")
                )

                TvActionButton(
                    text = "Audio (${state.audioTracks.size})",
                    icon = Icons.Default.Audiotrack,
                    onClick = { onTogglePanel(PlaybackPanel.AUDIO) },
                    modifier = Modifier.testTag("playback_audio_btn")
                )

                TvActionButton(
                    text = "Subtitles (${state.subtitleTracks.size})",
                    icon = Icons.Default.Subtitles,
                    onClick = { onTogglePanel(PlaybackPanel.SUBTITLES) },
                    modifier = Modifier.testTag("playback_subtitles_btn")
                )

                TvActionButton(
                    text = "${state.playbackSpeed}x",
                    icon = Icons.Default.Speed,
                    onClick = { onTogglePanel(PlaybackPanel.SPEED) },
                    modifier = Modifier.testTag("playback_speed_btn")
                )
            }
        }
    }
}

@Composable
private fun TrackAndSpeedPanelOverlay(
    state: PlaybackUiState,
    onSetSpeed: (Float) -> Unit,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onClose: () -> Unit
) {
    val panelFocus = remember { FocusRequester() }
    LaunchedEffect(state.activePanel) {
        runCatching { panelFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .padding(48.dp)
            .testTag("playback_selector_panel"),
        contentAlignment = Alignment.CenterEnd
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(DriveVueSurfaceElevated)
                .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (state.activePanel) {
                        PlaybackPanel.AUDIO -> "Audio Tracks"
                        PlaybackPanel.SUBTITLES -> "Subtitles"
                        PlaybackPanel.SPEED -> "Playback Speed"
                        PlaybackPanel.NONE -> ""
                    },
                    color = DriveVueTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                TvActionButton(
                    text = "Close",
                    icon = Icons.Default.Close,
                    onClick = onClose,
                    modifier = Modifier.testTag("panel_close_btn")
                )
            }

            when (state.activePanel) {
                PlaybackPanel.AUDIO -> {
                    if (state.audioTracks.isEmpty()) {
                        Text(
                            text = "No alternate audio tracks detected in this file.",
                            color = DriveVueTextSecondary,
                            fontSize = 14.sp
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.audioTracks, key = { it.id }) { track ->
                                TrackOptionRow(
                                    label = if (track.isSupported) track.label else "${track.label} (Unsupported)",
                                    selected = track.isSelected,
                                    enabled = track.isSupported,
                                    onClick = { onSelectAudioTrack(track.groupIndex, track.trackIndex) },
                                    modifier = if (track.isSelected) Modifier.focusRequester(panelFocus) else Modifier
                                )
                            }
                        }
                    }
                }

                PlaybackPanel.SUBTITLES -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "sub_off") {
                            TrackOptionRow(
                                label = "Off",
                                selected = state.subtitlesDisabled,
                                enabled = true,
                                onClick = onDisableSubtitles,
                                modifier = Modifier
                                    .focusRequester(panelFocus)
                                    .testTag("subtitle_off_option")
                            )
                        }
                        if (state.subtitleTracks.isEmpty()) {
                            item(key = "sub_empty") {
                                Text(
                                    text = "No embedded subtitle tracks detected.",
                                    color = DriveVueTextSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        } else {
                            items(state.subtitleTracks, key = { it.id }) { track ->
                                TrackOptionRow(
                                    label = track.label,
                                    selected = track.isSelected,
                                    enabled = track.isSupported,
                                    onClick = { onSelectSubtitleTrack(track.groupIndex, track.trackIndex) }
                                )
                            }
                        }
                    }
                }

                PlaybackPanel.SPEED -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PlaybackViewModel.SUPPORTED_SPEEDS, key = { it }) { speed ->
                            val selected = kotlin.math.abs(state.playbackSpeed - speed) < 0.01f
                            TrackOptionRow(
                                label = "${speed}x" + if (speed == 1.0f) " (Normal)" else "",
                                selected = selected,
                                enabled = true,
                                onClick = { onSetSpeed(speed) },
                                modifier = (if (selected) Modifier.focusRequester(panelFocus) else Modifier)
                                    .testTag("speed_option_${speed}")
                            )
                        }
                    }
                }

                PlaybackPanel.NONE -> Unit
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    isFocused -> Color(0xFF2D3348)
                    selected -> Color(0xFF24161A)
                    else -> DriveVueCardBg
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DriveVueFocusRing else if (selected) DriveVueRedAccent else DriveVueCardBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (enabled) DriveVueTextPrimary else DriveVueTextMuted,
            fontSize = 15.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = DriveVueRedAccent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PlaybackEndedOverlay(
    title: String,
    onReplay: () -> Unit,
    onBackClick: () -> Unit
) {
    val replayFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { replayFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDD07080C))
            .testTag("playback_ended_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.56f)
                .clip(RoundedCornerShape(16.dp))
                .background(DriveVueCardBg)
                .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Finished Watching",
                color = DriveVueTextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = title,
                color = DriveVueTextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvActionButton(
                    text = "Watch Again",
                    icon = Icons.Default.Replay,
                    style = TvButtonStyle.PRIMARY,
                    onClick = onReplay,
                    modifier = Modifier.focusRequester(replayFocus)
                )
                TvActionButton(
                    text = "Back to Details",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBackClick
                )
            }
        }
    }
}

@Composable
private fun PlaybackErrorOverlay(
    error: PlaybackGuidanceError,
    primaryFocus: FocusRequester,
    onRetry: () -> Unit,
    onReconnectAccount: () -> Unit,
    onBackClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE07080C))
            .padding(48.dp)
            .testTag("playback_error_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .clip(RoundedCornerShape(16.dp))
                .background(DriveVueDarkBg)
                .border(1.dp, DriveVueAmber.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = DriveVueAmber,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = error.title,
                    color = DriveVueTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = error.message,
                color = DriveVueTextSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                error.guidanceSteps.forEach { step ->
                    Text(
                        text = "•  $step",
                        color = DriveVueTextPrimary,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                when {
                    error.requiresReauth -> {
                        TvActionButton(
                            text = "Reconnect Google Account",
                            style = TvButtonStyle.PRIMARY,
                            onClick = onReconnectAccount,
                            modifier = Modifier
                                .focusRequester(primaryFocus)
                                .testTag("playback_error_reauth_btn")
                        )
                    }
                    error.canRetry -> {
                        TvActionButton(
                            text = "Retry Playback",
                            icon = Icons.Default.Refresh,
                            style = TvButtonStyle.PRIMARY,
                            onClick = onRetry,
                            modifier = Modifier
                                .focusRequester(primaryFocus)
                                .testTag("playback_error_retry_btn")
                        )
                    }
                }

                TvActionButton(
                    text = "Back to Details",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBackClick,
                    modifier = if (!error.requiresReauth && !error.canRetry) {
                        Modifier.focusRequester(primaryFocus)
                    } else {
                        Modifier
                    }.testTag("playback_error_back_btn")
                )
            }
        }
    }
}

internal fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
