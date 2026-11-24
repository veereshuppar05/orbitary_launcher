package com.orbit.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Process
import android.provider.MediaStore
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val iconSizePx = (context.resources.displayMetrics.density * 56f).toInt()

    suspend fun loadApps(): List<AppInfo> = withContext(Dispatchers.Default) {
        launcherApps.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != context.packageName }
            .map { info ->
                val component = info.componentName
                AppInfo(
                    key = component.flattenToString(),
                    label = info.label?.toString() ?: component.packageName,
                    packageName = component.packageName,
                    component = component,
                    icon = info.getIcon(0).toIconBitmap(iconSizePx).asImageBitmap(),
                    isSystem = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    /** Phone, messages, browser and camera apps, if the device has them. */
    fun defaultDockKeys(apps: List<AppInfo>): List<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        return intents
            .mapNotNull { pm.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }
            .mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg }?.key }
            .distinct()
            .take(LauncherViewModel.MAX_DOCK)
    }
}

/**
 * Renders an icon into a square bitmap. Adaptive icons are drawn without the system mask so the
 * UI can apply one consistent rounded-square shape to every app.
 */
private fun Drawable.toIconBitmap(size: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (this is AdaptiveIconDrawable) {
        val inset = size / 4
        val bg = background
        val fg = foreground
        bg?.setBounds(-inset, -inset, size + inset, size + inset)
        fg?.setBounds(-inset, -inset, size + inset, size + inset)
        bg?.draw(canvas)
        fg?.draw(canvas)
    } else {
        setBounds(0, 0, size, size)
        draw(canvas)
    }
    return bitmap
}
