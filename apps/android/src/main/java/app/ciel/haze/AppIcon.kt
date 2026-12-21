package app.ciel.haze

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherClassic", R.mipmap.ic_christmas_light, R.string.app_icon_default),
    WhiteOnBlack("LauncherMonochrome", R.mipmap.ic_monochrome, R.string.app_icon_monochrome),

    // Owns LauncherDefault, the entry enabled on install, so new and existing installs get it with no duplicate icon.
    Christmas("LauncherDefault", R.mipmap.ic_christmas, R.string.app_icon_christmas);

    private fun component(context: Context) =
        ComponentName(context.packageName, "app.ciel.haze.$alias")

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull {
                pm.getComponentEnabledSetting(it.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: Christmas
        }

        fun ensureOne(context: Context) {
            val pm = context.packageManager
            if (entries.none { pm.getComponentEnabledSetting(it.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED } &&
                pm.getComponentEnabledSetting(Christmas.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) apply(context, Christmas)
        }

        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
