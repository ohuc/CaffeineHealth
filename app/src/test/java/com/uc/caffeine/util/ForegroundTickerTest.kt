package com.uc.caffeine.util

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundTickerTest {

    @Test
    fun ticksImmediatelyAndThenEveryPeriodWhileActive() = runTest {
        val active = MutableStateFlow(true)
        val ticks = mutableListOf<Long>()
        val job = launch { foregroundTicker(active, 1_000L) { testScheduler.currentTime }.toList(ticks) }

        runCurrent()
        advanceTimeBy(2_500L)

        assertEquals(listOf(0L, 1_000L, 2_000L), ticks)
        job.cancel()
    }

    @Test
    fun stopsWhileInactiveAndTicksAtOnceWhenActiveAgain() = runTest {
        val active = MutableStateFlow(true)
        val ticks = mutableListOf<Long>()
        val job = launch { foregroundTicker(active, 1_000L) { testScheduler.currentTime }.toList(ticks) }
        runCurrent()

        active.value = false
        runCurrent()
        advanceTimeBy(10_000L)
        assertEquals("no ticks while the UI is stopped", listOf(0L), ticks)

        active.value = true
        runCurrent()
        assertEquals(listOf(0L, 10_000L), ticks)
        job.cancel()
    }

    @Test
    fun startsInactiveWithoutTicking() = runTest {
        val active = MutableStateFlow(false)
        val ticks = mutableListOf<Long>()
        val job = launch { foregroundTicker(active, 60_000L) { testScheduler.currentTime }.toList(ticks) }

        advanceTimeBy(600_000L)

        assertEquals(emptyList<Long>(), ticks)
        job.cancel()
    }
}
