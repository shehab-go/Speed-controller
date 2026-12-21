package com.shehabgo.speedinternet.core.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ResolvedUidApp(
    val uid: Int,
    val packageName: String?,
    val displayName: String,
    val isSystemApp: Boolean,
    val category: AppCategory = AppCategory.TOOLS,
)

class InstalledAppsRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val iconCache = LruCache<String, ImageBitmap>(MAX_CACHED_ICONS)
    private val labelCache = ConcurrentHashMap<String, String>()
    private val uidCache = ConcurrentHashMap<Int, ResolvedUidApp>()
    private val launchableCacheMutex = Mutex()
    private var cachedLaunchableApps: List<AppInfo>? = null
    private var cachedLaunchableAppsAtMs: Long = 0L

    fun invalidateCache() {
        cachedLaunchableApps = null
        cachedLaunchableAppsAtMs = 0L
    }

    suspend fun loadLaunchableApps(forceRefresh: Boolean = false): Result<List<AppInfo>> = withContext(ioDispatcher) {
        val nowMs = SystemClock.elapsedRealtime()
        if (!forceRefresh) {
            val cached = cachedLaunchableApps
            if (cached != null && (nowMs - cachedLaunchableAppsAtMs) < LAUNCHABLE_CACHE_TTL_MS) {
                return@withContext Result.success(cached)
            }
        }
        launchableCacheMutex.withLock {
            val lockedNowMs = SystemClock.elapsedRealtime()
            if (!forceRefresh) {
                val cached = cachedLaunchableApps
                if (cached != null && (lockedNowMs - cachedLaunchableAppsAtMs) < LAUNCHABLE_CACHE_TTL_MS) {
                    return@withLock Result.success(cached)
                }
            }
            val result = runCatching {
                val pm = context.packageManager
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(
                        launcherIntent,
                        PackageManager.ResolveInfoFlags.of(0L),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(launcherIntent, 0)
                }

                val seenPackages = HashSet<String>(resolved.size)
                val apps = ArrayList<AppInfo>(resolved.size)

                for (info in resolved) {
                    val activityInfo = info.activityInfo ?: continue
                    val pkgName = activityInfo.packageName ?: continue
                    if (pkgName == context.packageName || !seenPackages.add(pkgName)) continue

                    val appInfo = activityInfo.applicationInfo
                    val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkgName
                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val sysCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        appInfo.category
                    } else {
                        -1
                    }

                    val hasInternet = pm.checkPermission(
                        Manifest.permission.INTERNET,
                        pkgName,
                    ) == PackageManager.PERMISSION_GRANTED

                    apps += AppInfo(
                        packageName = pkgName,
                        uid = appInfo.uid,
                        displayName = label,
                        isSystemApp = isSystem,
                        systemCategory = sysCategory,
                        hasInternetPermission = hasInternet,
                    )
                    uidCache.putIfAbsent(
                        appInfo.uid,
                        ResolvedUidApp(
                            uid = appInfo.uid,
                            packageName = pkgName,
                            displayName = label,
                            isSystemApp = isSystem,
                        ),
                    )
                }

                apps.sortBy { it.displayName.lowercase() }
                apps
            }
            result.onSuccess { list ->
                cachedLaunchableApps = list
                cachedLaunchableAppsAtMs = SystemClock.elapsedRealtime()
            }
            result
        }
    }

    fun getCachedUidApp(uid: Int): ResolvedUidApp? = uidCache[uid]

    suspend fun resolveUidApp(
        uid: Int,
        androidSystemLabel: String,
    ): ResolvedUidApp {
        uidCache[uid]?.let { return it }
        return withContext(ioDispatcher) {
            uidCache[uid]?.let { return@withContext it }
            val resolved = if (uid == Process.SYSTEM_UID) {
                ResolvedUidApp(
                    uid = uid,
                    packageName = null,
                    displayName = androidSystemLabel,
                    isSystemApp = true,
                    category = AppCategory.SYSTEM,
                )
            } else {
                val pm = context.packageManager
                val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull().orEmpty()
                val chosenPkg = pkgs.firstOrNull { pkg ->
                    runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
                } ?: pkgs.firstOrNull()

                if (chosenPkg != null) {
                    val appInfo = runCatching { pm.getApplicationInfo(chosenPkg, 0) }.getOrNull()
                    val label = appInfo?.let {
                        runCatching { pm.getApplicationLabel(it)?.toString() }.getOrNull()
                    }?.takeIf { it.isNotBlank() } ?: chosenPkg
                    val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val sysCat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
                        appInfo.category
                    } else {
                        -1
                    }
                    ResolvedUidApp(
                        uid = uid,
                        packageName = chosenPkg,
                        displayName = label,
                        isSystemApp = isSystem,
                        category = inferAppCategory(chosenPkg, isSystem, sysCat),
                    )
                } else {
                    ResolvedUidApp(
                        uid = uid,
                        packageName = null,
                        displayName = androidSystemLabel,
                        isSystemApp = true,
                        category = AppCategory.SYSTEM,
                    )
                }
            }
            uidCache[uid] = resolved
            resolved
        }
    }

    suspend fun loadAppLabel(packageName: String): String {
        labelCache[packageName]?.let { return it }
        return withContext(ioDispatcher) {
            labelCache[packageName]?.let { return@withContext it }
            val pm = context.packageManager
            val label = runCatching {
                val appInfo = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(appInfo)?.toString()?.takeIf { it.isNotBlank() }
            }.getOrNull() ?: packageName.substringAfterLast('.')
            labelCache[packageName] = label
            label
        }
    }

    suspend fun loadAppIcon(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(ioDispatcher) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = drawableToBitmap(drawable, ICON_SIZE_PX).asImageBitmap()
                iconCache.put(packageName, bitmap)
                bitmap
            }.getOrNull()
        }
    }

    private fun inferAppCategory(packageName: String, isSystemApp: Boolean, systemCategory: Int): AppCategory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (systemCategory) {
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_AUDIO,
                -> return AppCategory.MEDIA
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
                ApplicationInfo.CATEGORY_PRODUCTIVITY,
                ApplicationInfo.CATEGORY_MAPS,
                ApplicationInfo.CATEGORY_NEWS,
                -> return AppCategory.TOOLS
            }
        }
        val pkg = packageName.lowercase()
        return when {
            pkg.contains("youtube") || pkg.contains("netflix") || pkg.contains("shahid") ||
                pkg.contains("spotify") || pkg.contains("twitch") || pkg.contains("tiktok") ||
                pkg.contains("musically") || pkg.contains("primevideo") -> AppCategory.MEDIA
            pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("instagram") ||
                pkg.contains("facebook") || pkg.contains("snapchat") || pkg.contains("twitter") ||
                pkg.contains("messenger") -> AppCategory.SOCIAL
            pkg.contains("game") || pkg.contains("pubg") || pkg.contains("freefire") ||
                pkg.contains("roblox") || pkg.contains("supercell") || pkg.contains("clash") -> AppCategory.GAMES
            isSystemApp && !pkg.contains("chrome") -> AppCategory.SYSTEM
            else -> AppCategory.TOOLS
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private companion object {
        const val MAX_CACHED_ICONS = 120
        const val ICON_SIZE_PX = 96
        const val LAUNCHABLE_CACHE_TTL_MS = 60_000L
    }
}
