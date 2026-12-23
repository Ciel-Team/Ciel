package app.ciel.haze.ui

import android.provider.Settings
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.compositionContext
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.activity.ComponentActivity
import app.ciel.haze.data.settings.AppSettings
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Compose animations take their speed from [MotionDurationScale]. Setting it to zero under Reduce
 * motion stops every animation at once, like Android's "Remove animations", without each component
 * checking.
 */
private class AppMotionScale(private val system: Float) : MotionDurationScale {
    override val scaleFactor: Float get() = if (AppSettings.reduceAnimation.value) 0f else system
}

/** Call before setContent. */
fun ComponentActivity.followReduceMotion() {
    val system = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    val context = AndroidUiDispatcher.CurrentThread + AppMotionScale(system)
    val recomposer = Recomposer(context)
    window.decorView.compositionContext = recomposer
    lifecycleScope.launch(context, start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
    lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = recomposer.cancel()
    })
}
