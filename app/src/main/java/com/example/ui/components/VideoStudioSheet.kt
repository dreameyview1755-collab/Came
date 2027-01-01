package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CameraCapabilityDetail
import com.example.core.ColorProfile
import com.example.core.NoiseReductionLevel
import com.example.core.SharpScanSettings
import com.example.core.StabilizationMode
import com.example.core.StabilizationStatus
import com.example.core.VideoProfile
import com.example.core.VideoStudioTab
import com.example.core.WhiteBalanceMode
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanelStrong
import com.example.ui.theme.GlassSurfacePill
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite
import java.util.Locale

@Composable
fun VideoStudioSheet(
    settings: SharpScanSettings,
    capability: CameraCapabilityDetail?,
    stabilizationStatus: StabilizationStatus,
    expanded: Boolean,
    activeTab: VideoStudioTab,
    onToggleExpanded: () -> Unit,
    onSelectTab: (VideoStudioTab) -> Unit,
    onSelectProfile: (VideoProfile) -> Unit,
    onSelectStabilization: (StabilizationMode) -> Unit,
    onSetVideoEv: (Int) -> Unit,
    onSetVideoWb: (WhiteBalanceMode) -> Unit,
    onSetVideoKelvin: (Int) -> Unit,
    onSetVideoColor: (ColorProfile) -> Unit,
    onSetVideoNr: (NoiseReductionLevel) -> Unit,
    onUpdateSettings: ((SharpScanSettings) -> SharpScanSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val evMin = capability?.evMinIndex ?: -6
    val evMax = capability?.evMaxIndex ?: 6
    val evStep = capability?.evStepFloat ?: 0.333f

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(GlassSurfacePill)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(24.dp))
                .clickable { onToggleExpanded() }
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("video_studio_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Tune, contentDescription = "Video Effects", tint = TitaniumWhite, modifier = Modifier.size(16.dp))
            Text(
                text = "EFFECTS · ${settings.videoProfile.id} · STAB ${settings.videoStabilization.label}",
                style = MaterialTheme.typography.labelMedium.copy(color = TitaniumWhite, fontSize = 10.sp)
            )
            Icon(
                if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                contentDescription = "Expand Video Effects",
                tint = TitaniumSilver,
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassPanelStrong)
                    .border(0.75.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VideoStudioTab.entries.forEach { tab ->
                        StudioPillChip(
                            label = tab.label,
                            selected = tab == activeTab,
                            onClick = { onSelectTab(tab) },
                            testTag = "video_tab_${tab.name.lowercase()}"
                        )
                    }
                }

                when (activeTab) {
                    VideoStudioTab.FORMAT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VideoProfile.entries.forEach { p ->
                                val isSupported = capability?.supportedVideoProfiles?.contains(p) ?: true
                                StudioPillChip(
                                    label = if (isSupported) p.id else "${p.id} (N/A)",
                                    selected = settings.videoProfile == p,
                                    onClick = { onSelectProfile(p) },
                                    testTag = "video_profile_${p.id}"
                                )
                            }
                        }
                        val reason = capability?.unsupportedVideoReasons?.get(settings.videoProfile)
                        Text(
                            text = reason ?: "Active profile: ${settings.videoProfile.label} (no silent downgrade).",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (reason != null) StatusWarning else TitaniumSilver
                            )
                        )
                    }

                    VideoStudioTab.STAB -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StabilizationMode.entries.forEach { m ->
                                StudioPillChip(
                                    label = m.label,
                                    selected = settings.videoStabilization == m,
                                    onClick = { onSelectStabilization(m) },
                                    testTag = "video_stab_${m.name.lowercase()}"
                                )
                            }
                        }
                        Text(
                            text = "Software sensor stabilization: ${stabilizationStatus.label}. Uses safe crop margin — not hardware OIS/EIS or gimbal.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (stabilizationStatus == StabilizationStatus.ACTIVE) StatusHealthy else StatusWarning
                            )
                        )
                    }

                    VideoStudioTab.EXPOSURE -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Video Exposure (independent from Photo)", style = MaterialTheme.typography.bodySmall)
                            Text(
                                String.format(Locale.ENGLISH, "%+.1f EV", settings.videoEvIndex * evStep),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Slider(
                            value = settings.videoEvIndex.toFloat(),
                            onValueChange = { onSetVideoEv(it.toInt()) },
                            valueRange = evMin.toFloat()..evMax.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = TitaniumWhite,
                                activeTrackColor = TitaniumWhite,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.height(26.dp)
                        )
                    }

                    VideoStudioTab.WB -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WhiteBalanceMode.entries.forEach { wb ->
                                StudioPillChip(
                                    label = wb.label,
                                    selected = settings.videoWbMode == wb,
                                    onClick = { onSetVideoWb(wb) }
                                )
                            }
                        }
                        if (settings.videoWbMode == WhiteBalanceMode.KELVIN) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Kelvin", style = MaterialTheme.typography.bodySmall)
                                Text("${settings.videoKelvin}K", style = MaterialTheme.typography.labelMedium)
                            }
                            Slider(
                                value = settings.videoKelvin.toFloat(),
                                onValueChange = { onSetVideoKelvin(it.toInt()) },
                                valueRange = 2000f..10000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = TitaniumWhite,
                                    activeTrackColor = TitaniumWhite,
                                    inactiveTrackColor = Color(0x33FFFFFF)
                                ),
                                modifier = Modifier.height(26.dp)
                            )
                        }
                    }

                    VideoStudioTab.FOCUS -> {
                        LabeledGlassSlider("Focus Pull Target", settings.videoFocusPullTarget, 0f..1f) { v ->
                            onUpdateSettings { it.copy(videoFocusPullTarget = v) }
                        }
                        StudioPillChip(
                            label = if (settings.videoSubjectTracking) "Subject Tracking: ON" else "Subject Tracking: OFF",
                            selected = settings.videoSubjectTracking,
                            onClick = { onUpdateSettings { it.copy(videoSubjectTracking = !it.videoSubjectTracking) } }
                        )
                    }

                    VideoStudioTab.COLOR -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ColorProfile.entries.forEach { cp ->
                                StudioPillChip(
                                    label = cp.label,
                                    selected = settings.videoColorProfile == cp,
                                    onClick = { onSetVideoColor(cp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("NR", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterVertically))
                            NoiseReductionLevel.entries.forEach { nr ->
                                StudioPillChip(
                                    label = nr.label,
                                    selected = settings.videoNoiseReduction == nr,
                                    onClick = { onSetVideoNr(nr) }
                                )
                            }
                        }
                    }

                    VideoStudioTab.FX -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioPillChip(
                                label = if (settings.videoCinematicBokeh) "Cinematic Bokeh: ON" else "Cinematic Bokeh: OFF",
                                selected = settings.videoCinematicBokeh,
                                onClick = { onUpdateSettings { it.copy(videoCinematicBokeh = !it.videoCinematicBokeh) } }
                            )
                            StudioPillChip(
                                label = if (settings.videoAudioEnabled) "Audio: ON" else "Audio: MUTED",
                                selected = settings.videoAudioEnabled,
                                onClick = { onUpdateSettings { it.copy(videoAudioEnabled = !it.videoAudioEnabled) } }
                            )
                        }
                        Text(
                            "Cinematic Bokeh uses offline temporal segmentation preview and respects device thermal headroom.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
