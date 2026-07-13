package com.example.notificationexplorer.ui

import android.media.MediaPlayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * A minimal audio player bar for voice notes / audio messages.
 * Uses Android's built-in [MediaPlayer] — no extra dependency required.
 *
 * Usage: `MediaPlayerBar(path = "/data/user/0/.../wa_media/file.ogg")`
 */
@Composable
fun MediaPlayerBar(path: String, modifier: Modifier = Modifier) {
    var isPlaying  by remember { mutableStateOf(false) }
    var progress   by remember { mutableFloatStateOf(0f) }
    var duration   by remember { mutableIntStateOf(0) }
    var playerReady by remember { mutableStateOf(false) }

    val player = remember(path) {
        try {
            MediaPlayer().apply {
                setDataSource(path)
                prepare()
            }
        } catch (_: Exception) {
            null
        }
    }

    LaunchedEffect(player) {
        if (player != null) {
            try {
                duration = player.duration.coerceAtLeast(0)
                playerReady = true
            } catch (_: Exception) {
                playerReady = false
            }
        }
    }

    // Poll playback position while playing.
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                val mp = player ?: break
                try {
                    if (!mp.isPlaying) {
                        isPlaying = false
                        progress = 0f
                        break
                    }
                    val dur = mp.duration
                    progress = if (dur > 0) mp.currentPosition.toFloat() / dur else 0f
                } catch (_: Exception) {
                    isPlaying = false
                    progress = 0f
                    break
                }
                delay(150)
            }
        }
    }

    DisposableEffect(path) {
        onDispose {
            try { player?.release() } catch (_: Exception) { }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        SmallFloatingActionButton(
            onClick = {
                val mp = player ?: return@SmallFloatingActionButton
                try {
                    if (isPlaying) {
                        mp.pause()
                        isPlaying = false
                    } else {
                        mp.start()
                        isPlaying = true
                    }
                } catch (_: Exception) {
                    isPlaying = false
                }
            },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }

        Spacer(Modifier.width(8.dp))

        Slider(
            value = progress,
            onValueChange = { v ->
                progress = v
                try {
                    player?.let { mp ->
                        val dur = mp.duration
                        if (dur > 0) {
                            mp.seekTo((v * dur).toInt())
                        }
                    }
                } catch (_: Exception) {}
            },
            enabled = playerReady,
            modifier = Modifier.weight(1f)
        )

        Spacer(Modifier.width(8.dp))

        Text(
            text = formatMs(if (isPlaying) (progress * duration).toInt() else duration),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatMs(millis: Int): String {
    val total = (millis / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
