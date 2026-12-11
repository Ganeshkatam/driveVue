package com.drivevue.tv.ui.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.ui.components.TvActionButton
import com.drivevue.core.ui.components.TvButtonStyle
import com.drivevue.core.ui.components.TvMetaBadge
import com.drivevue.core.ui.theme.DriveVueCardBg
import com.drivevue.core.ui.theme.DriveVueCardBorder
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueTextMuted
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary

/**
 * Phase 4 -> Phase 5 handoff surface displayed when launching playback before Media3 is integrated.
 */
@Composable
fun PlaybackStagingScreen(
    item: MovieCatalogItem?,
    startFromBeginning: Boolean,
    onSaveDemoProgress: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { backFocus.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
            .padding(48.dp)
            .testTag("playback_staging_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .clip(RoundedCornerShape(16.dp))
                .background(DriveVueCardBg)
                .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = item?.title ?: "Media Playback",
                color = DriveVueTextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val modeLabel = if (startFromBeginning || item?.canResume != true) {
                    "Start from 0:00"
                } else {
                    "Resume from ${item.formattedResumeTimestamp()}"
                }
                TvMetaBadge(text = modeLabel)
                item?.technicalBadges?.forEach { TvMetaBadge(text = it) }
            }

            Text(
                text = "Media3 authenticated Google Drive Range-request streaming, audio/subtitle tracks, and automatic resume tracking will be wired here in Phase 5.",
                color = DriveVueTextSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )

            item?.let {
                Text(
                    text = "Target Drive file: ${it.fileName} (${it.driveFileId})",
                    color = DriveVueTextMuted,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvActionButton(
                    text = "Back to Details",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    style = TvButtonStyle.PRIMARY,
                    onClick = onBackClick,
                    modifier = Modifier.focusRequester(backFocus)
                )

                if (item != null) {
                    TvActionButton(
                        text = "Save Sample Resume (42m)",
                        icon = Icons.Default.PlayCircle,
                        onClick = onSaveDemoProgress
                    )
                }
            }
        }
    }
}
