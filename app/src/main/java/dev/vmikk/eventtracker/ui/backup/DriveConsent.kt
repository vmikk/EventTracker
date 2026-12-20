package dev.vmikk.eventtracker.ui.backup

import android.app.PendingIntent
import android.content.IntentSender
import dev.vmikk.eventtracker.domain.backup.ConsentRequest

/** The sender to launch with `ActivityResultContracts.StartIntentSenderForResult` (see [ConsentRequest]). */
val ConsentRequest.intentSender: IntentSender get() = (platformHandle as PendingIntent).intentSender
