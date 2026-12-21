package dev.vmikk.eventtracker.data.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.domain.lock.AppLockAvailability
import javax.inject.Inject

/** [AppLockAvailability] that checks for biometric or device-credential support. */
class BiometricAppLockAvailability @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AppLockAvailability {
    override fun canLock(): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) ==
            BiometricManager.BIOMETRIC_SUCCESS
}
