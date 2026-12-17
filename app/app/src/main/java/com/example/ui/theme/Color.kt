package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.domain.model.ThreatSeverity

// Obsidian Field Telemetry Dark Palette
val ObsidianBg = Color(0xFF0B111A)
val ObsidianSurface = Color(0xFF111A27)
val ObsidianSurfaceHigh = Color(0xFF182436)
val ObsidianSurfaceHighest = Color(0xFF213148)
val ObsidianOutline = Color(0xFF2C3F59)
val ObsidianTextPrimary = Color(0xFFF0F6FC)
val ObsidianTextSecondary = Color(0xFF9FB2C9)

// Crisp Daylight Field Light Palette
val DaylightBg = Color(0xFFF3F6FA)
val DaylightSurface = Color(0xFFFFFFFF)
val DaylightSurfaceHigh = Color(0xFFE9EFF6)
val DaylightOutline = Color(0xFFCBD5E1)
val DaylightTextPrimary = Color(0xFF0F172A)
val DaylightTextSecondary = Color(0xFF475569)

// Brand & Sensor Accents
val CyanBeacon = Color(0xFF22D3EE)
val CyanBeaconDeep = Color(0xFF0891B2)
val TealPulse = Color(0xFF14B8A6)
val AmberWatch = Color(0xFFF59E0B)

// Threat Severity Semantic Colors
val SeverityCritical = Color(0xFFFF4D6D)
val SeverityHigh = Color(0xFFFF7A33)
val SeverityModerate = Color(0xFFF59E0B)
val SeverityAdvisory = Color(0xFF38BDF8)
val SeverityClear = Color(0xFF10B981)

fun ThreatSeverity.accentColor(): Color = when (this) {
    ThreatSeverity.CRITICAL -> SeverityCritical
    ThreatSeverity.HIGH -> SeverityHigh
    ThreatSeverity.MODERATE -> SeverityModerate
    ThreatSeverity.ADVISORY -> SeverityAdvisory
    ThreatSeverity.NORMAL -> SeverityClear
}
