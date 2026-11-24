package com.fridgewizard.app.domain.update

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [UpdateRequiredState] tek seferlik tamponlu olay teslimi testleri (issue #237). */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateRequiredStateTest {

    @Test
    fun `abone yokken yayilan olay sonradan abone olan ilk toplayiciya teslim edilir`() = runTest {
        val state = UpdateRequiredState()

        state.notifyUpdateRequired()
        assertTrue(state.isUpdateRequired.value)

        val events = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        assertEquals(1, events.size)
        collector.cancel()
    }

    @Test
    fun `olay ilk toplayici tarafindan tuketilince ikinci toplayici tekrar almaz`() = runTest {
        val state = UpdateRequiredState()
        state.notifyUpdateRequired()

        val firstEvents = mutableListOf<Unit>()
        val firstCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.events.collect { firstEvents.add(it) }
        }
        advanceUntilIdle()
        firstCollector.cancel()

        val secondEvents = mutableListOf<Unit>()
        val secondCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.events.collect { secondEvents.add(it) }
        }
        advanceUntilIdle()

        assertEquals(1, firstEvents.size)
        assertTrue("ikinci toplayıcı aynı olayı tekrar almamalı", secondEvents.isEmpty())
        secondCollector.cancel()
    }

    @Test
    fun `clear bekleyen olayi dusurur ve sonradan abone olan toplayiciya teslim edilmez`() = runTest {
        val state = UpdateRequiredState()
        state.notifyUpdateRequired()
        assertTrue(state.isUpdateRequired.value)

        state.clear()
        assertFalse(state.isUpdateRequired.value)

        val events = mutableListOf<Unit>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        assertTrue("clear sonrası bekleyen olay teslim edilmemeli", events.isEmpty())
        collector.cancel()
    }

    @Test
    fun `abone yokken birden fazla bildirim tek olaya birlestirilir ve clear sonrasi akis acik kalir`() = runTest {
        val state = UpdateRequiredState()
        state.notifyUpdateRequired()
        state.notifyUpdateRequired()

        val firstEvents = mutableListOf<Unit>()
        val firstCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.events.collect { firstEvents.add(it) }
        }
        advanceUntilIdle()
        assertEquals(1, firstEvents.size)
        firstCollector.cancel()

        state.clear()
        state.notifyUpdateRequired()

        val secondEvents = mutableListOf<Unit>()
        val secondCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.events.collect { secondEvents.add(it) }
        }
        advanceUntilIdle()
        assertEquals(1, secondEvents.size)
        secondCollector.cancel()
    }
}
