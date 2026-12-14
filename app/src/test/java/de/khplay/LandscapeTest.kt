package de.khplay

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class LandscapeTest {
    // Reproduce a system scale getter that initializes snapshot state on first use.
    private class LazyScale(var setting: Float) : MotionDurationScale {
        val state = mutableFloatStateOf(-1f)
        override val scaleFactor: Float
            get() {
                state.floatValue = setting
                return state.floatValue
            }
    }

    @Test fun startupWithAnimationsEnabled() = runBlocking {
        val motion = LazyScale(1f)
        val frame = CompletableDeferred<Unit>()
        val job = launch(motion) { animateLandscape { frame.complete(Unit) } }
        try {
            withTimeout(3000) { frame.await() }
            assertEquals(1f, motion.state.floatValue, 0f)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun startupWithAnimationsOffThenEnabled() = runBlocking {
        val motion = LazyScale(0f)
        val frame = CompletableDeferred<Unit>()
        val job = launch(motion, start = CoroutineStart.UNDISPATCHED) {
            animateLandscape { frame.complete(Unit) }
        }
        try {
            assertEquals(0f, motion.state.floatValue, 0f)
            delay(200)
            assertFalse(frame.isCompleted)
            motion.setting = 0.5f
            withTimeout(3000) { frame.await() }
        } finally {
            job.cancelAndJoin()
        }
    }
}
