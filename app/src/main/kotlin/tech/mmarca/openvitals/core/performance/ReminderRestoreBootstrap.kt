package tech.mmarca.openvitals.core.performance

import androidx.lifecycle.DefaultLifecycleObserver
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Re-planned the hydration, mindfulness and cycle reminders on every start.
 * Diario Palestra removed those sections, so nothing is left to restore; the
 * observer stays so the startup wiring keeps its shape.
 */
@Singleton
class ReminderRestoreBootstrap @Inject constructor() : DefaultLifecycleObserver
