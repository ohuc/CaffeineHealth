package com.uc.caffeine.util

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/**
 * Emits [clock] at once and then every [periodMillis] while [active] is true, and stops while it
 * is false.
 *
 * The ViewModel's live counters and chart are started eagerly so the UI never waits for them,
 * which also keeps their tickers subscribed for the ViewModel's whole life. Gating the ticker on
 * whether the UI is started stops the per-second and per-minute recalculation while the app is in
 * the background; it resumes, with a fresh tick, when the UI starts again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun foregroundTicker(
    active: Flow<Boolean>,
    periodMillis: Long,
    clock: () -> Long = System::currentTimeMillis,
): Flow<Long> = active.distinctUntilChanged().transformLatest { on ->
    if (!on) return@transformLatest
    while (true) {
        emit(clock())
        delay(periodMillis)
    }
}
