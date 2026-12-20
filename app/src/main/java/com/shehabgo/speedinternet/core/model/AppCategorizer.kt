package com.shehabgo.speedinternet.core.model

import android.content.pm.ApplicationInfo
import android.os.Build

/**
 * Shared deterministic app categorizer used across Smart Scenarios, Settings,
 * and background automation triggers.
 */
object AppCategorizer {
    fun categorize(app: AppInfo): AppCategory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (app.systemCategory) {
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_AUDIO,
                -> return AppCategory.MEDIA
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
            }
        }
        val pkg = app.packageName.lowercase()
        return when {
            pkg.contains("youtube") || pkg.contains("netflix") || pkg.contains("shahid") ||
                pkg.contains("spotify") || pkg.contains("twitch") || pkg.contains("tiktok") ||
                pkg.contains("musically") || pkg.contains("primevideo") -> AppCategory.MEDIA
            pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("instagram") ||
                pkg.contains("facebook") || pkg.contains("snapchat") || pkg.contains("twitter") ||
                pkg.contains("messenger") -> AppCategory.SOCIAL
            pkg.contains("game") || pkg.contains("pubg") || pkg.contains("freefire") ||
                pkg.contains("roblox") || pkg.contains("supercell") || pkg.contains("clash") -> AppCategory.GAMES
            app.isSystemApp -> AppCategory.SYSTEM
            else -> AppCategory.TOOLS
        }
    }
}
