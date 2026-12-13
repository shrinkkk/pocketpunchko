package com.shrinkkk.pocketpunch.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrinkkk.pocketpunch.R

/** App settings over the device; tap outside, Done or back to close. */
@Composable
fun SettingsSheet(settings: AppSettings, onChange: (AppSettings) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth(PANEL_WIDTH)
                .clip(RoundedCornerShape(16.dp))
                .background(Panel)
                // Swallow taps so touching the panel doesn't close it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BasicText(stringResource(R.string.settings_title), style = TitleStyle)
            SettingRow(
                title = stringResource(R.string.setting_drum_layering),
                description = stringResource(R.string.setting_drum_layering_description),
                checked = settings.drumLayering,
                onCheckedChange = { onChange(settings.copy(drumLayering = it)) },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                BasicText(
                    stringResource(R.string.settings_done),
                    style = TitleStyle.copy(color = Accent, fontSize = 16.sp),
                    modifier = Modifier.clickable(onClick = onClose).padding(8.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = BodyStyle.copy(fontWeight = FontWeight.SemiBold))
            BasicText(description, style = BodyStyle.copy(color = Muted, fontSize = 13.sp))
        }
        Spacer(Modifier.width(12.dp))
        Toggle(checked)
    }
}

@Composable
private fun Toggle(checked: Boolean) {
    Canvas(Modifier.size(width = 44.dp, height = 26.dp)) {
        val radius = size.height / 2
        drawRoundRect(if (checked) Accent else Track, cornerRadius = CornerRadius(radius))
        val x = if (checked) size.width - radius else radius
        drawCircle(Color.White, radius = radius * 0.8f, center = Offset(x, radius))
    }
}

private const val PANEL_WIDTH = 0.86f
private val Scrim = Color(0x99000000)
private val Panel = Color(0xFF1F2A45)
private val Accent = Color(0xFFE8873A)
private val Track = Color(0xFF4A5470)
private val Muted = Color(0xFFB8BCC8)
private val TitleStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
private val BodyStyle = TextStyle(color = Color.White, fontSize = 15.sp)
