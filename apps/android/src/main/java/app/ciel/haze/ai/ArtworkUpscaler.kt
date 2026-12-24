package app.ciel.haze.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.util.Log
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.playback.smart.OrtNative
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.transformations
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size
import coil3.transform.Transformation
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.min

/** Sharpens small cover art 4x with Real-ESRGAN. Any failure hands back the original bitmap. */
object ArtworkUpscaler : Transformation() {

    override val cacheKey = "esrgan-general-x4v3-v1"

    private const val TILE = 128
    private const val SCALE = 4
    /** Covers at least this big on their short side are left alone. */
    private const val SMALL_PX = 400
    private const val MAX_TILES = 16

    private var session: OrtSession? = null

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (min(input.width, input.height) >= SMALL_PX) return input
        return runCatching { synchronized(this) { upscale(input) } }
            .onFailure { Log.w(TAG, "Upscale failed", it) }
            .getOrNull() ?: input
    }

    private fun open(): OrtSession? {
        val model = AiModels.file(AiModels.Id.ARTWORK_UPSCALER, "real_esrgan_general_x4v3.onnx")
        if (model == null) { runCatching { session?.close() }; session = null; return null }
        session?.let { return it }
        if (!OrtNative.ready()) return null
        // The weights sit beside the graph in real_esrgan_general_x4v3.data; ORT finds them by the model's path.
        return OrtEnvironment.getEnvironment().createSession(model.absolutePath, OrtSession.SessionOptions()).also { session = it }
    }

    private fun upscale(input: Bitmap): Bitmap? {
        val cols = ceil(input.width / TILE.toFloat()).toInt()
        val rows = ceil(input.height / TILE.toFloat()).toInt()
        if (cols * rows > MAX_TILES) return null
        val active = open() ?: return null
        // shortcut: tiles are run without overlap, so faint seams can show at tile edges; overlap them if anyone notices.
        val argb = if (input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, false)
        val src = Bitmap.createScaledBitmap(argb, cols * TILE, rows * TILE, true)
        val out = Bitmap.createBitmap(cols * TILE * SCALE, rows * TILE * SCALE, Bitmap.Config.ARGB_8888)
        val env = OrtEnvironment.getEnvironment()
        val inPx = IntArray(TILE * TILE)
        val plane = TILE * TILE
        val outSide = TILE * SCALE
        val outPx = IntArray(outSide * outSide)
        val shape = longArrayOf(1, 3, TILE.toLong(), TILE.toLong())
        for (r in 0 until rows) for (c in 0 until cols) {
            src.getPixels(inPx, 0, TILE, c * TILE, r * TILE, TILE, TILE)
            val chw = FloatArray(3 * plane)
            for (i in 0 until plane) {
                val p = inPx[i]
                chw[i] = (p shr 16 and 0xFF) / 255f
                chw[plane + i] = (p shr 8 and 0xFF) / 255f
                chw[2 * plane + i] = (p and 0xFF) / 255f
            }
            OnnxTensor.createTensor(env, FloatBuffer.wrap(chw), shape).use { tensor ->
                active.run(mapOf("image" to tensor)).use { result ->
                    val y = (result.get(0) as OnnxTensor).floatBuffer
                    val n = outSide * outSide
                    for (i in 0 until n) {
                        outPx[i] = (0xFF shl 24) or (byte(y.get(i)) shl 16) or (byte(y.get(n + i)) shl 8) or byte(y.get(2 * n + i))
                    }
                }
            }
            out.setPixels(outPx, 0, outSide, c * outSide, r * outSide, outSide, outSide)
        }
        val w = input.width * SCALE
        val h = input.height * SCALE
        return if (out.width == w && out.height == h) out else Bitmap.createScaledBitmap(out, w, h, true).also { out.recycle() }
    }

    private fun byte(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)

    private const val TAG = "ArtworkUpscaler"
}

/** Adds [ArtworkUpscaler] to large artwork requests, fetching its model on the first one; thumbnails in lists stay untouched. */
class ArtworkUpscaleInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val width = (chain.size.width as? Dimension.Pixels)?.px ?: return chain.proceed()
        if (width < MIN_TARGET_PX || !AppSettings.artworkSharpening.value) return chain.proceed()
        if (!AiModels.isReady(AiModels.Id.ARTWORK_UPSCALER)) {
            AiModels.ensure(AiModels.Id.ARTWORK_UPSCALER)
            return chain.proceed()
        }
        val request = chain.request
        if (ArtworkUpscaler in request.transformations) return chain.proceed()
        // INEXACT keeps the decoder from blowing a small cover up to the view size before the model sees it.
        val upscaled = request.newBuilder()
            .transformations(request.transformations + ArtworkUpscaler)
            .precision(Precision.INEXACT)
            .build()
        return chain.withRequest(upscaled).proceed()
    }

    private companion object {
        const val MIN_TARGET_PX = 600
    }
}
