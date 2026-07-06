package com.example.notificationexplorer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A coloured circle displaying the first letter of [name].
 * The colour is deterministically derived from the hash of [name] so the same
 * contact always gets the same colour.  Matches WhatsApp's avatar style.
 */

private val avatarPalette = listOf(
    Color(0xFFF44336), Color(0xFFE91E63), Color(0xFF9C27B0),
    Color(0xFF673AB7), Color(0xFF3F51B5), Color(0xFF2196F3),
    Color(0xFF009688), Color(0xFF4CAF50), Color(0xFFFF9800),
    Color(0xFF795548), Color(0xFF607D8B), Color(0xFF00BCD4)
)

@Composable
fun AvatarCircle(
    name: String?,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val initial = name
        ?.firstOrNull { it.isLetter() }
        ?.uppercaseChar()
        ?.toString()
        ?: "?"

    val colorIndex = (name?.hashCode()?.and(0x7FFF_FFFF) ?: 0) % avatarPalette.size
    val bgColor = avatarPalette[colorIndex]
    val fontSize = (size.value * 0.42f).sp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
    ) {
        val finalInitial = if (initial.length > 1) initial.take(1) else initial
        Text(
            text = finalInitial,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize
        )
    }
}
