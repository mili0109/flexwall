package com.flexwall.wallpaper

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class WallpaperCapabilities(
    val supported: Boolean,
    /** Confirmado por el sistema, no supuesto. */
    val activeOnHome: Boolean,
    val hasHinge: Boolean,
)

/** Solo mecanismos públicos de Android: consultar el estado y abrir el selector del sistema. */
class WallpaperController @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = WallpaperManager.getInstance(context)

    fun capabilities() = WallpaperCapabilities(
        supported = manager.isWallpaperSupported && manager.isSetWallpaperAllowed &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_WALLPAPER),
        activeOnHome = manager.wallpaperInfo?.packageName == context.packageName,
        hasHinge = Build.VERSION.SDK_INT >= 30 &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE),
    )

    /** Abre la vista previa del sistema con FLEXWALL; si no existe, la lista de fondos animados. */
    fun openSystemPicker(from: Context): Boolean {
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, FlexwallWallpaperService::class.java),
        )
        return listOf(direct, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)).any {
            try { from.startActivity(it); true } catch (_: ActivityNotFoundException) { false }
        }
    }
}
