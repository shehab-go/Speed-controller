package com.shehabgo.speedinternet.core.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.shehabgo.speedinternet.core.model.AppInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val iconCache = LruCache<String, ImageBitmap>(MAX_CACHED_ICONS)

    suspend fun loadLaunchableApps(): Result<List<AppInfo>> = withContext(ioDispatcher) {
        runCatching {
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

                apps += AppInfo(
                    packageName = pkgName,
                    uid = appInfo.uid,
                    displayName = label,
                    isSystemApp = isSystem,
                    systemCategory = sysCategory,
                )
            }

            apps.sortBy { it.displayName.lowercase() }
            apps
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
    }
}
