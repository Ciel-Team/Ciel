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
 * Every Compose animation reads its speed from the [MotionDurationScale] in its coroutine
 * context. Giving the window's recomposer one that drops to zero under Reduce motion stills
 * the whole app at once (icons, presses, crossfades, sheets), as Android's own
 * "Remove animations" does, instead of each component checking the setting.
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
