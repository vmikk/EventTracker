package dev.vmikk.eventtracker.di

import javax.inject.Qualifier

/** Qualifier for the IO-bound [CoroutineDispatcher]. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Qualifier for the default, CPU-bound [CoroutineDispatcher]. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** Process-wide scope for work that must outlive a screen (e.g. finishing a write after the user navigates away). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** Preferences file of per-widget settings (`widget_config`), separate from the backed-up app settings. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class WidgetConfigStore
