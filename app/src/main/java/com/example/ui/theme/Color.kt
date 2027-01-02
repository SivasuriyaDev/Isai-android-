package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Legacy aliases kept for backwards-compatibility across DSP/Audio modules,
// while UI screens should consume IsaiTheme.colors / MaterialTheme.colorScheme.
val ObsidianBackground = Color(0xFF0C0F16)
val ObsidianSurface = Color(0xFF10141D)
val ObsidianElevated = Color(0xFF151A25)
val ObsidianCard = Color(0xFF1B2130)
val ObsidianBorder = Color(0xFF262E40)

val EmeraldPrimary = Color(0xFF1DE4C4)
val EmeraldBright = Color(0xFF2BF0D2)
val EmeraldContainer = Color(0xFF0D332D)

val WarmAmber = Color(0xFFF59E0B)
val RoseAccent = Color(0xFFF43F5E)
val CyanAccent = Color(0xFF22D3EE)
val VioletAccent = Color(0xFF7C5CFF)
val CrimsonError = Color(0xFFEF4444)

val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

@Immutable
data class IsaiPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val card: Color,
    val inputSurface: Color,
    val border: Color,
    val navBarBg: Color,
    val navSelected: Color,
    val navUnselected: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentPlayPill: Color,
    val onAccentPlayPill: Color,
    val accentFab: Color,
    val onAccentFab: Color,
    val equalizerBar: Color,
    val heartLiked: Color,
    val linkColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val miniPlayerBg: Color,
    val miniPlayerBorder: Color,
    val playerGradientTop: Color,
    val playerGradientBottom: Color,
    val artBorderStart: Color,
    val artBorderEnd: Color,
    val playBtnStart: Color,
    val playBtnEnd: Color,
    val waveformPlayedStart: Color,
    val waveformPlayedEnd: Color,
    val waveformUnplayed: Color,
    val waveformThumb: Color,
    val chipContainer: Color,
    val chipSelectedContainer: Color,
    val chipSelectedContent: Color,
    val danger: Color
)

val DarkIsaiPalette = IsaiPalette(
    isDark = true,
    background = Color(0xFF0B0E15),
    surface = Color(0xFF10141D),
    elevated = Color(0xFF151A26),
    card = Color(0xFF1A202E),
    inputSurface = Color(0xFF171C28),
    border = Color(0xFF252D3F),
    navBarBg = Color(0xFF0E121A),
    navSelected = Color(0xFF1EE3C3),
    navUnselected = Color(0xFF7C8598),
    accentPrimary = Color(0xFF1EE3C3),
    accentSecondary = Color(0xFF7C5CFF),
    accentPlayPill = Color(0xFF1EE3C3),
    onAccentPlayPill = Color(0xFF071311),
    accentFab = Color(0xFF1EE3C3),
    onAccentFab = Color(0xFF071311),
    equalizerBar = Color(0xFF1EE3C3),
    heartLiked = Color(0xFFF43F5E),
    linkColor = Color(0xFF22D3EE),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    miniPlayerBg = Color(0xFF191F2C),
    miniPlayerBorder = Color(0xFF293246),
    playerGradientTop = Color(0xFF171C2B),
    playerGradientBottom = Color(0xFF0B0E15),
    artBorderStart = Color(0xFF22D3EE),
    artBorderEnd = Color(0xFF8B5CF6),
    playBtnStart = Color(0xFF22D3EE),
    playBtnEnd = Color(0xFF7C5CFF),
    waveformPlayedStart = Color(0xFF6366F1),
    waveformPlayedEnd = Color(0xFF1EE3C3),
    waveformUnplayed = Color(0xFF333C4F),
    waveformThumb = Color(0xFF22F2D1),
    chipContainer = Color(0xFF1A202E),
    chipSelectedContainer = Color(0xFF1EE3C3),
    chipSelectedContent = Color(0xFF071311),
    danger = Color(0xFFEF4444)
)

val LightIsaiPalette = IsaiPalette(
    isDark = false,
    background = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    elevated = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    inputSurface = Color(0xFFE9EEF5),
    border = Color(0xFFE2E8F0),
    navBarBg = Color(0xFFFFFFFF),
    navSelected = Color(0xFF3B5BDB),
    navUnselected = Color(0xFF64748B),
    accentPrimary = Color(0xFF3B5BDB),
    accentSecondary = Color(0xFF5B5FEF),
    accentPlayPill = Color(0xFFEF4444),
    onAccentPlayPill = Color(0xFFFFFFFF),
    accentFab = Color(0xFF5B5FEF),
    onAccentFab = Color(0xFFFFFFFF),
    equalizerBar = Color(0xFF14B8A6),
    heartLiked = Color(0xFFEF4444),
    linkColor = Color(0xFF3B5BDB),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    textMuted = Color(0xFF94A3B8),
    miniPlayerBg = Color(0xFFFFFFFF),
    miniPlayerBorder = Color(0xFFE2E8F0),
    playerGradientTop = Color(0xFFEEF2F8),
    playerGradientBottom = Color(0xFFF6F8FC),
    artBorderStart = Color(0xFFE2E8F0),
    artBorderEnd = Color(0xFFCBD5E1),
    playBtnStart = Color(0xFF5B5FEF),
    playBtnEnd = Color(0xFF4F46E5),
    waveformPlayedStart = Color(0xFFF43F5E),
    waveformPlayedEnd = Color(0xFFFB7185),
    waveformUnplayed = Color(0xFFD5DCE6),
    waveformThumb = Color(0xFFEF4444),
    chipContainer = Color(0xFFE9EEF5),
    chipSelectedContainer = Color(0xFF3B5BDB),
    chipSelectedContent = Color(0xFFFFFFFF),
    danger = Color(0xFFDC2626)
)
