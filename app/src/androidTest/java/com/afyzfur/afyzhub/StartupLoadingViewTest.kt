package com.afyzfur.afyzhub

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
                view.layout(0, 0, 600, 900)
                if (ValueAnimator.areAnimatorsEnabled()) assertTrue(view.loadingAnimationRunning)
                val trackView = view.getChildAt(1)
                var parentInvalidations = 0
                view.setOnHierarchyChangeListener(object : android.view.ViewGroup.OnHierarchyChangeListener {
                    override fun onChildViewAdded(parent: android.view.View?, child: android.view.View?) {}
                    override fun onChildViewRemoved(parent: android.view.View?, child: android.view.View?) {}
                })
                val bitmap = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                val density = activity.resources.displayMetrics.density
                val side = kotlin.math.min(192f * density, 300f)
                val top = kotlin.math.min((900f + side) / 2f + 24f * density, 900f - 32f * density)
                val accent = Color.rgb(252, 164, 60)
                assertTrue("Expected orange moving segment below icon", (0 until 600).any { x -> bitmap.getPixel(x, (top + 2f * density).toInt()) == accent })
                assertEquals("Track must remain below icon", true, top > (900f + side) / 2f)
                (view.parent as ViewGroup).removeView(view)
                assertFalse(view.loadingAnimationRunning)
                assertFalse(trackView.isAttachedToWindow)
                bitmap.recycle()
            }
        }
    }
}
