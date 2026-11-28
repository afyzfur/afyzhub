package com.afyzfur.afyzhub

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import com.afyzfur.afyzhub.ui.theme.StartupLoadingView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupLoadingViewTest {
    @Test fun loadingTrackIsBelowIconAndStopsAfterRemoval() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val view = StartupLoadingView(activity)
                activity.addContentView(view, ViewGroup.LayoutParams(600, 900))
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, 600, 900)
                if (ValueAnimator.areAnimatorsEnabled()) assertTrue(view.loadingAnimationRunning)
                val icon = view.getChildAt(0)
                val track = view.getChildAt(1)
                assertTrue("Loading redraw area must be smaller than the screen", track.width < view.width && track.height < view.height / 10)
                assertTrue("Track must remain below icon", track.top > icon.bottom)
                val bitmap = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                val accent = Color.rgb(252, 164, 60)
                assertTrue("Expected orange moving segment below icon", (track.left until track.right).any { x -> bitmap.getPixel(x, track.top + track.height / 2) == accent })
                (view.parent as ViewGroup).removeView(view)
                assertFalse(view.loadingAnimationRunning)
                assertFalse(track.isAttachedToWindow)
                bitmap.recycle()
            }
        }
    }
}
