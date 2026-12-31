package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Roam Scout 2.0 — Editorial Atlas Palette (Deep Alpine Spruce & Vivid Terracotta)
val ScoutTealPrimary = Color(0xFF0B5D56)
val ScoutTealOnPrimary = Color(0xFFFFFFFF)
val ScoutTealContainer = Color(0xFFD2ECE7)
val ScoutTealOnContainer = Color(0xFF00201C)

val ScoutAmberSecondary = Color(0xFFB84E14)
val ScoutAmberOnSecondary = Color(0xFFFFFFFF)
val ScoutAmberContainer = Color(0xFFFCE9DB)
val ScoutAmberOnContainer = Color(0xFF361400)

val ScoutSlateTertiary = Color(0xFF1E3F4B)
val ScoutSlateOnTertiary = Color(0xFFFFFFFF)
val ScoutSlateContainer = Color(0xFFD5E6EC)
val ScoutSlateOnContainer = Color(0xFF09222B)

val LightBackground = Color(0xFFF6F7F4)
val LightOnBackground = Color(0xFF11201F)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF11201F)
val LightSurfaceVariant = Color(0xFFE6ECE8)
val LightOnSurfaceVariant = Color(0xFF425451)
val LightOutline = Color(0xFF6E807D)
val LightOutlineVariant = Color(0xFFC8D4D1)
val LightSurfaceContainerLow = Color(0xFFF1F4F1)
val LightSurfaceContainer = Color(0xFFEBEFEA)
val LightSurfaceContainerHigh = Color(0xFFE2E8E3)

// Dark Mode — Deep Fjord Atlas
val DarkPrimary = Color(0xFF6ED3C8)
val DarkOnPrimary = Color(0xFF003731)
val DarkPrimaryContainer = Color(0xFF004F48)
val DarkOnPrimaryContainer = Color(0xFFD2ECE7)

val DarkSecondary = Color(0xFFF5A46C)
val DarkOnSecondary = Color(0xFF4E2000)
val DarkSecondaryContainer = Color(0xFF6E3100)
val DarkOnSecondaryContainer = Color(0xFFFCE9DB)

val DarkTertiary = Color(0xFFA0CAD8)
val DarkOnTertiary = Color(0xFF0C303C)
val DarkTertiaryContainer = Color(0xFF1E4452)
val DarkOnTertiaryContainer = Color(0xFFD5E6EC)

val DarkBackground = Color(0xFF0B1617)
val DarkOnBackground = Color(0xFFE3ECEB)
val DarkSurface = Color(0xFF122224)
val DarkOnSurface = Color(0xFFE3ECEB)
val DarkSurfaceVariant = Color(0xFF213638)
val DarkOnSurfaceVariant = Color(0xFFB3C5C3)
val DarkOutline = Color(0xFF7D9290)
val DarkOutlineVariant = Color(0xFF304648)
val DarkSurfaceContainerLow = Color(0xFF152729)
val DarkSurfaceContainer = Color(0xFF1A2E30)
val DarkSurfaceContainerHigh = Color(0xFF22373A)

val SignalCrimson = Color(0xFFBA1A1A)
val SignalCrimsonDark = Color(0xFFFFB4AB)
val PositiveEmerald = Color(0xFF0E6642)
val PositiveEmeraldContainer = Color(0xFFD2F0E2)
val WarningGold = Color(0xFF8C5300)
val WarningGoldContainer = Color(0xFFFDF0D5)

// Dark-theme-aware semantic status surfaces and dark hero banners
@Composable
fun positiveContainerColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF123B2B)
    else PositiveEmeraldContainer

@Composable
fun positiveContentColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF7CE2B2)
    else PositiveEmerald

@Composable
fun warningContainerColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF3D2E0A)
    else WarningGoldContainer

@Composable
fun warningContentColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFF5C96B)
    else Color(0xFF7A4900)

@Composable
fun slateBannerContainerColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF183642)
    else ScoutSlateTertiary

@Composable
fun slateBannerContentColor(): Color = Color.White
