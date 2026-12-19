package dev.vmikk.eventtracker.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** Process-wide scope for work that must outlive a screen (e.g. finishing a write after the user navigates away). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
