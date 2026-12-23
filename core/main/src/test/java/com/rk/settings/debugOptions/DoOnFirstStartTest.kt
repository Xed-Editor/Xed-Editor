package com.rk.settings.debugOptions

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class DoOnFirstStartTest {

    private class FakeOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle
            get() = registry
    }

    @Test
    fun waitsForTheAppToReachTheForeground() {
        val owner = FakeOwner()
        owner.registry.currentState = Lifecycle.State.CREATED
        var runs = 0

        owner.lifecycle.doOnFirstStart { runs++ }
        assertEquals(0, runs)

        owner.registry.currentState = Lifecycle.State.STARTED
        assertEquals(1, runs)
    }

    @Test
    fun runsImmediatelyWhenAlreadyInTheForeground() {
        val owner = FakeOwner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        var runs = 0

        owner.lifecycle.doOnFirstStart { runs++ }

        assertEquals(1, runs)
    }

    @Test
    fun runsOnlyOnce() {
        val owner = FakeOwner()
        owner.registry.currentState = Lifecycle.State.STARTED
        var runs = 0

        owner.lifecycle.doOnFirstStart { runs++ }
        owner.registry.currentState = Lifecycle.State.CREATED
        owner.registry.currentState = Lifecycle.State.STARTED

        assertEquals(1, runs)
    }
}
