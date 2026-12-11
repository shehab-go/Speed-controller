package com.shehabgo.speedinternet.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// ==============================================================================
// Speed Gauge Utility Radius System Tokens
// ==============================================================================

val Radius0 = RoundedCornerShape(0.dp)
val Radius100 = RoundedCornerShape(8.dp)   // Soft peach directional arrow badges
val Radius200 = RoundedCornerShape(12.dp)  // Compact chips & inline tags
val Radius300 = RoundedCornerShape(15.dp)  // Top floating squircle icon buttons
val Radius400 = RoundedCornerShape(16.dp)  // Floating row pills, selector triggers, primary CTA pills
val Radius450 = RoundedCornerShape(18.dp)  // Compact tier tiles
val Radius500 = RoundedCornerShape(20.dp)  // Split metric card & major floating cards
val Radius600 = RoundedCornerShape(24.dp)  // Modal dialogs & sheets
val Radius700 = RoundedCornerShape(28.dp)
val Radius800 = RoundedCornerShape(32.dp)
val Radius900 = RoundedCornerShape(40.dp)
val RadiusFull = CircleShape               // Concentric power orb, circular flags, pivot cap

// Material 3 Shapes mapping
val Shapes = Shapes(
    extraSmall = Radius100, // 8.dp
    small = Radius200,      // 12.dp
    medium = Radius300,     // 15.dp
    large = Radius400,      // 16.dp
    extraLarge = Radius500, // 20.dp
)
