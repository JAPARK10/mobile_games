package com.realmdefenders.game.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ── Palette ───────────────────────────────────────────────────────────────────
val DeepNavy      = Color(0xFF0A0E1A)
val MidnightBlue  = Color(0xFF111827)
val DarkSlate     = Color(0xFF1E293B)
val SlateGray     = Color(0xFF334155)
val GoldAccent    = Color(0xFFFFD700)
val GoldDark      = Color(0xFFB8860B)
val EmeraldGreen  = Color(0xFF10B981)
val CrimsonRed    = Color(0xFFEF4444)
val CrimsonDark   = Color(0xFF991B1B)
val IceBlue       = Color(0xFF38BDF8)
val PurpleAccent  = Color(0xFF8B5CF6)
val OrangeAccent  = Color(0xFFF97316)
val TextPrimary   = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val SurfaceCard   = Color(0xFF1E293B)

private val DarkColorScheme = darkColorScheme(
    primary        = GoldAccent,
    onPrimary      = DeepNavy,
    primaryContainer   = GoldDark,
    secondary      = IceBlue,
    onSecondary    = DeepNavy,
    tertiary       = EmeraldGreen,
    background     = DeepNavy,
    onBackground   = TextPrimary,
    surface        = MidnightBlue,
    onSurface      = TextPrimary,
    surfaceVariant = DarkSlate,
    onSurfaceVariant = TextSecondary,
    error          = CrimsonRed,
    onError        = TextPrimary
)

@Composable
fun RealmDefendersTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
