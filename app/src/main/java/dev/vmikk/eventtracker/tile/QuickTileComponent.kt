package dev.vmikk.eventtracker.tile

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The Quick Settings tile is shipped DISABLED (`android:enabled="false"`), so it doesn't even show up in the system's
 * tile editor until the user chooses an event type for it in Settings (user request 2026-12-20: no change to OS UI
 * without consent). Disabling it again (type "None") also removes an added tile from the panel.
 */
object QuickTileComponent {
    fun setEnabled(context: Context, enabled: Boolean) {
        val component = ComponentName(context, QuickLogTileService::class.java)
        val target = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        val pm = context.packageManager
        if (pm.getComponentEnabledSetting(component) != target) {
            pm.setComponentEnabledSetting(component, target, PackageManager.DONT_KILL_APP)
        }
    }
}
