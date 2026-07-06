package com.example.notificationexplorer.ui

import androidx.compose.ui.graphics.Color

// ── Brand palette ─────────────────────────────────────────────────────────────
val WATeal        = Color(0xFF128C7E)   // Primary (top bars, icons)
val WAGreen       = Color(0xFF25D366)   // Secondary / FAB / sent bubbles
val WADarkGreen   = Color(0xFF075E54)   // Dark-mode primary / status bar
val WABlue        = Color(0xFF34B7F1)   // Links / seen indicators
val WAGray        = Color(0xFF8696A0)   // Secondary text, timestamps

// ── Gradient pair for TopAppBar (teal → deep blue) ───────────────────────────
val GradientStart = Color(0xFF0F9B8E)   // vibrant teal
val GradientEnd   = Color(0xFF1A56A0)   // deep blue

// ── Bubble colours — light mode ───────────────────────────────────────────────
val OutgoingBubble     = Color(0xFFD9FDD3)   // Sent  (soft green)
val IncomingBubble     = Color(0xFFFFFFFF)   // Received (white)

// ── Bubble colours — dark mode ────────────────────────────────────────────────
val OutgoingBubbleDark = Color(0xFF005C4B)   // Sent  (dark teal-green)
val IncomingBubbleDark = Color(0xFF1F2C34)   // Received (dark navy)

// ── Chat wallpaper backgrounds ────────────────────────────────────────────────
val WallpaperLight = Color(0xFFEAE2D7)   // Classic WA beige
val WallpaperDark  = Color(0xFF0D1B22)   // WA dark navy

// ── Deletion tombstone ────────────────────────────────────────────────────────
val DeletedColor   = Color(0xFF8696A0)
