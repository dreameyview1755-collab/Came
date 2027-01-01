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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Visibility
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ApertureStop
import com.example.core.BokehStrengthLevel
import com.example.core.BokehStyle
import com.example.core.PortraitDiagnosticView
import com.example.core.PortraitLighting
import com.example.core.PortraitQuality
import com.example.core.PortraitTab
import com.example.core.SharpScanSettings
import com.example.core.SkinToneMode
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanelStrong
import com.example.ui.theme.GlassSurfacePill
import com.example.ui.theme.MaskDiagnosticCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite

@Composable
fun PortraitStudioSheet(
    settings: SharpScanSettings,
    expanded: Boolean,
    activeTab: PortraitTab,
    lastModelUsed: String,
    lastInferenceMs: Long,
    onToggleExpanded: () -> Unit,
    onSelectTab: (PortraitTab) -> Unit,
    onBokehStrength: (BokehStrengthLevel) -> Unit,
    onBokehStyle: (BokehStyle) -> Unit,
    onAperture: (ApertureStop) -> Unit,
    onSkinTone: (SkinToneMode) -> Unit,
    onLighting: (PortraitLighting) -> Unit,
    onQuality: (PortraitQuality) -> Unit,
    onDiagnosticView: (PortraitDiagnosticView) -> Unit,
    onUpdateSettings: ((SharpScanSettings) -> SharpScanSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Collapsible pill bar (keeps viewfinder unobstructed by default)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(GlassSurfacePill)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(24.dp))
                .clickable { onToggleExpanded() }
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("portrait_studio_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.BlurOn, contentDescription = "Portrait Studio", tint = TitaniumWhite, modifier = Modifier.size(16.dp))
            Text(
                text = "${settings.bokehStyle.label.take(14)} · ${settings.apertureStop.label} · ${settings.bokehStrength.label}",
                style = MaterialTheme.typography.labelMedium.copy(color = TitaniumWhite, fontSize = 10.sp)
            )
            Icon(
                if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                contentDescription = "Expand Portrait Studio",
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
                // 6 Tabs: BOKEH, APERTURE, BEAUTY, SKIN, LIGHTING, FOCUS
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PortraitTab.entries.forEach { tab ->
                        StudioPillChip(
                            label = tab.label,
                            selected = tab == activeTab,
                            onClick = { onSelectTab(tab) },
                            testTag = "portrait_tab_${tab.name.lowercase()}"
                        )
                    }
                }

                when (activeTab) {
                    PortraitTab.BOKEH -> {
                        // Strength row: OFF -> LOW -> MEDIUM -> HIGH
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("STRENGTH", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 4.dp))
                            BokehStrengthLevel.entries.forEach { lvl ->
                                StudioPillChip(
                                    label = lvl.label,
                                    selected = settings.bokehStrength == lvl,
                                    onClick = { onBokehStrength(lvl) },
                                    testTag = "bokeh_strength_${lvl.name.lowercase()}"
                                )
                            }
                        }
                        // 11 distinct optical bokeh styles
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BokehStyle.entries.forEach { style ->
                                StudioPillChip(
                                    label = style.label,
                                    selected = settings.bokehStyle == style,
                                    onClick = { onBokehStyle(style) },
                                    testTag = "bokeh_style_${style.name.lowercase()}"
                                )
                            }
                        }
                        Text(
                            text = "${settings.bokehStyle.subtitle} — full-body protected mask (${lastModelUsed}, ${lastInferenceMs}ms)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    PortraitTab.APERTURE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ApertureStop.entries.forEach { stop ->
                                StudioPillChip(
                                    label = stop.label,
                                    selected = settings.apertureStop == stop,
                                    onClick = { onAperture(stop) },
                                    testTag = "aperture_${stop.name.lowercase()}"
                                )
                            }
                        }
                        Text(
                            "Computational depth-of-field simulation (not a physical lens aperture).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    PortraitTab.BEAUTY -> {
                        LabeledGlassSlider("Skin Texture", settings.skinTexture, 0f..1f) { v ->
                            onUpdateSettings { it.copy(skinTexture = v) }
                        }
                        LabeledGlassSlider("Skin Smoothness", settings.skinSmoothness, 0f..0.75f) { v ->
                            onUpdateSettings { it.copy(skinSmoothness = v) }
                        }
                        LabeledGlassSlider("Face Light", settings.faceLight, 0f..0.8f) { v ->
                            onUpdateSettings { it.copy(faceLight = v) }
                        }
                        LabeledGlassSlider("Natural Retouch", settings.naturalRetouch, 0f..0.75f) { v ->
                            onUpdateSettings { it.copy(naturalRetouch = v) }
                        }
                    }

                    PortraitTab.SKIN -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SkinToneMode.entries.forEach { tone ->
                                StudioPillChip(
                                    label = tone.label,
                                    selected = settings.skinToneMode == tone,
                                    onClick = { onSkinTone(tone) }
                                )
                            }
                        }
                        LabeledGlassSlider("Highlight Recovery", settings.highlightAdjust, -0.5f..0.5f) { v ->
                            onUpdateSettings { it.copy(highlightAdjust = v) }
                        }
                        LabeledGlassSlider("Shadow Detail", settings.shadowAdjust, -0.3f..0.5f) { v ->
                            onUpdateSettings { it.copy(shadowAdjust = v) }
                        }
                        Text(
                            "Natural skin tones preserved — automatic skin whitening is disabled.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    PortraitTab.LIGHTING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PortraitLighting.entries.forEach { preset ->
                                StudioPillChip(
                                    label = preset.label,
                                    selected = settings.portraitLighting == preset,
                                    onClick = { onLighting(preset) }
                                )
                            }
                        }
                    }

                    PortraitTab.FOCUS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Visibility, contentDescription = "Mask Diagnostics", tint = MaskDiagnosticCyan, modifier = Modifier.size(16.dp))
                            Text("MASK VIEW", style = MaterialTheme.typography.labelSmall)
                            PortraitDiagnosticView.entries.forEach { dv ->
                                StudioPillChip(
                                    label = dv.label,
                                    selected = settings.portraitDiagnosticView == dv,
                                    onClick = { onDiagnosticView(dv) },
                                    testTag = "mask_diag_${dv.name.lowercase()}"
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PortraitQuality.entries.forEach { q ->
                                StudioPillChip(
                                    label = q.label,
                                    selected = settings.portraitQuality == q,
                                    onClick = { onQuality(q) }
                                )
                            }
                        }
                        Text(
                            "Inspect full-body mask: Cyan = protected person (hands, fingers, legs, shoes, hair), Red = blurred background.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudioPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val mod = Modifier
        .minimumInteractiveComponentSize()
        .height(34.dp)
        .clip(RoundedCornerShape(17.dp))
        .background(if (selected) TitaniumWhite else Color(0x22FFFFFF))
        .border(0.75.dp, if (selected) TitaniumWhite else GlassBorder, RoundedCornerShape(17.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp)
    Box(
        modifier = if (testTag != null) mod.testTag(testTag) else mod,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) ObsidianVoid else TitaniumSilver,
            maxLines = 1
        )
    }
}

@Composable
fun LabeledGlassSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall.copy(color = TitaniumSilver))
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(color = CoolSlate))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = TitaniumWhite,
                activeTrackColor = TitaniumWhite,
                inactiveTrackColor = Color(0x33FFFFFF)
            ),
            modifier = Modifier.height(26.dp)
        )
    }
}
