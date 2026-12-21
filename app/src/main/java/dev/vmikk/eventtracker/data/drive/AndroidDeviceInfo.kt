package dev.vmikk.eventtracker.data.drive

import android.os.Build
import dev.vmikk.eventtracker.BuildConfig
import javax.inject.Inject

/** [DeviceInfo] read from the platform `Build` constants. */
class AndroidDeviceInfo @Inject constructor() : DeviceInfo {
    override val deviceName: String
        get() {
            val model = Build.MODEL.orEmpty()
            val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.titlecase() }
            return if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
        }
    override val appVersion: String get() = BuildConfig.VERSION_NAME
}
