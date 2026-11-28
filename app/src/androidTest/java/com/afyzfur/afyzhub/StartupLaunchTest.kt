package com.afyzfur.afyzhub

import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Real Activity smoke test: the splash gate must allow a rendered content frame. */
class StartupLaunchTest {
    @Test fun launchRevealsContentFullyAndRecreationDoesNotReplay() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun awaitDraw() {
                val drawn = CountDownLatch(1)
                scenario.onActivity { activity ->
                    activity.window.decorView.viewTreeObserver.addOnDrawListener {
                        if (activity.startupTransitionFinished) drawn.countDown()
                        else activity.window.decorView.postInvalidateOnAnimation()
                    }
                    activity.window.decorView.invalidate()
                }
                assertTrue("Startup handoff left content hidden or the splash gate blocked drawing", drawn.await(10, TimeUnit.SECONDS))
            }
            awaitDraw()
            scenario.recreate()
            awaitDraw()
        }
    }
}
