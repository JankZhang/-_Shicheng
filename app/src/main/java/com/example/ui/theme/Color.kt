package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand Palette: "Porcelain & Deep Cobalt" (Light) / "Obsidian & Luminous Gold" (Dark)
val BrandIndigo = Color(0xFF1E4ED8)      // Deep Klein Cobalt
val BrandIndigoDark = Color(0xFF7AA2F7)  // Luminous Periwinkle Cobalt
val BrandTeal = Color(0xFF0F8B7D)        // Jade Teal
val BrandTealDark = Color(0xFF56D4C4)    // Luminous Jade
val BrandAmber = Color(0xFFD97706)       // Burnished Amber Gold
val BrandAmberDark = Color(0xFFF5B971)   // Champagne Luminous Gold
val BrandCrimson = Color(0xFFD93838)     // Vermilion Accent
val BrandCrimsonDark = Color(0xFFFF7B7B) // Soft Coral Red

// Light Surface Hierarchy (Warm Porcelain & Alabaster Paper)
val PaperBackground = Color(0xFFF6F4EF)         // Warm Alabaster Canvas
val PaperSurface = Color(0xFFFFFFFF)            // Crisp Porcelain Card
val PaperSurfaceLow = Color(0xFFFCFBF8)         // Soft Ivory Surface
val PaperSurfaceContainer = Color(0xFFEFECE5)   // Warm Stone Container
val PaperSurfaceHigh = Color(0xFFE6E2D8)        // Deep Stone Container
val PaperOnSurface = Color(0xFF151822)          // Deep Ink Charcoal
val PaperOnSurfaceVariant = Color(0xFF5E6575)   // Editorial Slate
val PaperOutline = Color(0xFFCCC6BA)            // Crisp Stone Outline
val PaperOutlineVariant = Color(0xFFE5E0D6)     // Delicate Hairline Border

// Dark Surface Hierarchy (True AMOLED Obsidian & Brushed Slate)
val AmoledBackground = Color(0xFF000000)        // Pure AMOLED Black
val AmoledSurface = Color(0xFF0D1017)           // Deep Midnight Obsidian
val AmoledSurfaceLow = Color(0xFF121620)        // Elevated Card Base
val AmoledSurfaceContainer = Color(0xFF181D2A)  // Soft Slate Container
val AmoledSurfaceHigh = Color(0xFF22293A)       // High Contrast Slate
val AmoledOnSurface = Color(0xFFF3F5FA)         // Crisp Porcelain Ink
val AmoledOnSurfaceVariant = Color(0xFF98A3B8)  // Soft Silver Slate
val AmoledOutline = Color(0xFF39445C)           // Slate Border
val AmoledOutlineVariant = Color(0xFF232B3D)    // Delicate Rim Hairline

// Atmospheric Accent Tokens
val HeroCobaltDeep = Color(0xFF132D63)
val HeroGoldWarm = Color(0xFFF3C677)
val FocusMidnightTop = Color(0xFF0B1226)
val FocusMidnightBottom = Color(0xFF141E3C)

// Semantic Priority & Quadrant Accents
val PriorityHighColor = Color(0xFFD93838)
val PriorityMediumColor = Color(0xFFD97706)
val PriorityLowColor = Color(0xFF1E4ED8)

val QuadrantUrgentImportant = Color(0xFFD93838)
val QuadrantImportant = Color(0xFF1E4ED8)
val QuadrantUrgent = Color(0xFFD97706)
val QuadrantNormal = Color(0xFF64748B)

// Shared Preset Palettes (Tags, Events, Habits, Countdowns, Courses)
val PresetSixColors = listOf(
    0xFF1E4ED8L, // 钴蓝
    0xFF0F8B7DL, // 翠青
    0xFFD93838L, // 朱砂
    0xFF7C3AEDL, // 鸢尾紫
    0xFFD97706L, // 琥珀金
    0xFF2E7D32L  // 松柏绿
)

val PresetCourseColors = listOf(
    0xFF1E4ED8L, 0xFF0F8B7DL, 0xFFD93838L, 0xFF7C3AEDL, 0xFFD97706L, 0xFF2E7D32L,
    0xFF3949ABL, 0xFF0284C7L, 0xFFC2185BL, 0xFF795548L, 0xFF5E35B1L, 0xFF475569L,
    0xFF0D9488L, 0xFFEA580CL, 0xFFDB2777L, 0xFF4F46E5L, 0xFF65A30DL, 0xFF0891B2L
)

val PresetCountdownColors = listOf(
    0xFF1E4ED8L, 0xFF0F8B7DL, 0xFFD93838L, 0xFF7C3AEDL, 0xFFD97706L
)
