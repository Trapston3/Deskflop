package com.deskflop.app.presentation.theme

import androidx.compose.ui.graphics.Color

// ── Background & Surface ─────────────────────────────────────────────────
/** Deep void black — root background. */
val Background = Color(0xFF010409)

/** Dark navy — primary surface (cards, sheets). */
val Surface = Color(0xFF0D1117)

/** Slightly lighter navy — elevated surfaces and containers. */
val SurfaceVariant = Color(0xFF161B22)

/** Subtle border/outline color. */
val Outline = Color(0xFF30363D)

/** Highest-elevation surface for overlays and dialogs. */
val SurfaceBright = Color(0xFF1C2128)

// ── Primary Accent (Cyan / Blue) ─────────────────────────────────────────
/** Vibrant sky blue — primary buttons, links, focus rings. */
val Primary = Color(0xFF58A6FF)

/** Muted blue — primary containers and selected states. */
val PrimaryContainer = Color(0xFF1F3A5F)

/** White text on primary-colored surfaces. */
val OnPrimary = Color(0xFFFFFFFF)

/** Light text on primary containers. */
val OnPrimaryContainer = Color(0xFFC8E1FF)

// ── Secondary Accent (Green) ─────────────────────────────────────────────
/** Fresh green — success indicators, connected states. */
val Secondary = Color(0xFF3FB950)

/** Muted green for secondary containers. */
val SecondaryContainer = Color(0xFF1B3D27)

/** Dark text on secondary-colored surfaces. */
val OnSecondary = Color(0xFFFFFFFF)

/** Light text on secondary containers. */
val OnSecondaryContainer = Color(0xFFAFF5B4)

// ── Tertiary Accent (Purple) ─────────────────────────────────────────────
/** Soft purple — tertiary actions and decorative accents. */
val Tertiary = Color(0xFFBC8CFF)

/** Muted purple container. */
val TertiaryContainer = Color(0xFF2D1F4E)

/** White text on tertiary surfaces. */
val OnTertiary = Color(0xFFFFFFFF)

/** Light purple on tertiary containers. */
val OnTertiaryContainer = Color(0xFFE2D0FF)

// ── Error ────────────────────────────────────────────────────────────────
/** Alert red — errors, destructive actions. */
val Error = Color(0xFFF85149)

/** Muted red container for error backgrounds. */
val ErrorContainer = Color(0xFF5C1D18)

/** White text on error surfaces. */
val OnError = Color(0xFFFFFFFF)

/** Light red text on error containers. */
val OnErrorContainer = Color(0xFFFFD7D5)

// ── Text & Icon Colors ───────────────────────────────────────────────────
/** High-emphasis text on dark backgrounds. */
val OnSurface = Color(0xFFE6EDF3)

/** Medium-emphasis text — subtitles, secondary info. */
val OnSurfaceVariant = Color(0xFF8B949E)

/** High-emphasis text on the root background. */
val OnBackground = Color(0xFFE6EDF3)

// ── Utility ──────────────────────────────────────────────────────────────
/** Inverse surface for snackbars and toasts. */
val InverseSurface = Color(0xFFE6EDF3)

/** Text on inverse surface. */
val InverseOnSurface = Color(0xFF0D1117)

/** Inverse primary for special highlights. */
val InversePrimary = Color(0xFF1A5296)

/** Scrim overlay for modals and bottom sheets. */
val Scrim = Color(0xFF000000)
