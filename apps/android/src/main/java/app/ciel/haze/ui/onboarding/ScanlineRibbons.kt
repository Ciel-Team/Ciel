package app.ciel.haze.ui.onboarding

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.Shader
import android.util.Half
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

/**
 * Scanline Ribbons (Originkit), at its reference settings. The ribbons' fields are polynomials fitted to the
 * reference clip; they don't move, so they're worked out once per size into a small half-float grid ([field])
 * and the shader only reads it. Dropped: the pointer lens, tap ripples, fwidth edge widening and the vignette (0).
 */
internal object ScanlineRibbons {
    /** Speed 33 of a 0.96 s loop, in loops a second. */
    const val RATE = 0.6875f
    private const val GW = 73
    private const val GH = 49
    private const val TILES = 12

    private class Sheet(
        val theta: FloatArray,
        val base: FloatArray,
        val cos: Array<FloatArray>,
        val sin: Array<FloatArray>,
        val level: FloatArray,
        val jump: Float,
    )

    private val SHEET_X = Sheet(
        theta = floatArrayOf(0f, -0.18472f, 0.063791f, -2.4674f, -0.30862f, 1.3581f, 0.068638f, -0.26441f, 2.4866f, -1.0065f, -0.11158f, 1.4406f, -0.8544f, -0.57504f, 0.2585f, -0.11936f, -1.9371f, -0.95029f, 2.6798f, 0.65337f, -0.9659f, -0.49596f, 1.369f, -0.97513f, -0.76446f, 0.71441f, -0.61922f, 0.86067f, 0.61521f, -0.62971f, -0.17398f, -0.45693f, 0.56897f, 0.44002f, -0.066871f, 0.12892f),
        base = floatArrayOf(1.2167f, 0.15954f, -0.31084f, -0.27128f, 0.023358f, 0.2191f, 0.16087f, -0.38162f, -0.095718f, -0.095981f, -0.35808f, 0.19888f, 0.45882f, -0.43272f, -0.15606f, -0.017375f, 0.19432f, -0.072248f, 0.21876f, 0.42143f, 0.043533f, -0.095195f, 0.3378f, 0.030271f, 0.20472f, -0.041809f, -0.22691f, -0.16472f),
        cos = arrayOf(
            floatArrayOf(-0.00075461f, 0.010768f, -0.032198f, 0.030493f, -0.0015911f, -0.024965f, 0.00016261f, 0.017682f, 0.0082209f, -0.042638f, 0.026053f, 0.035373f, -0.01131f, 0.0012969f, -0.049681f, -0.022215f, -0.019685f, 0.01534f, -0.048206f, 0.078906f, 0.0060233f),
            floatArrayOf(0.030593f, -0.033489f, -0.039847f, 0.038793f, 0.036233f, -0.033698f, -0.045859f, -0.025772f, 0.083481f, 0.020775f, -0.033198f, -0.040719f, 0.091588f, -0.0016501f, -0.024346f, 0.013434f, 0.010872f, -0.039077f, 0.012408f, -0.043927f, 0.01893f),
            floatArrayOf(-0.0013874f, 0.0085449f, -0.021623f, 0.0013451f, 0.031436f, -0.020077f, 0.0081644f, -0.0024613f, 0.0056423f, -0.014871f, -0.00026289f, 0.012217f, 0.014803f, -0.022075f, -0.0057679f, -0.029585f, -0.00045248f, 0.034765f, -0.010061f, -0.0046735f, 0.01329f),
            floatArrayOf(0.008355f, -0.019591f, -0.016914f, 0.055018f, -0.0085181f, -0.018983f, -0.020398f, 0.021549f, 0.011229f, -0.0060158f, -0.011992f, -0.012571f, 0.0055901f, 0.042702f, -0.044854f, 0.022719f, -0.040066f, 0.021074f, 0.0022746f, 0.003877f, -0.0032001f),
            floatArrayOf(-0.0012926f, 0.0051981f, -0.0026418f, -0.017273f, 0.020964f, -0.0045104f, 0.006081f, -0.016594f, 0.028367f, 0.0060758f, -0.030202f, -0.00094654f, 0.011737f, -0.029185f, 0.0197f, -0.023642f, 0.012131f, 0.0013679f, 0.0092725f, -0.015342f, 0.014888f),
            floatArrayOf(0.002859f, -0.0063286f, -0.01102f, 0.022173f, 0.0044004f, -0.013163f, -0.012955f, 0.011961f, 0.019083f, 0.0000017877f, -0.016881f, 0.0081683f, -0.0204f, -0.0069586f, 0.018705f, 0.019634f, -0.0092801f, -0.017104f, -0.010153f, 0.017119f, -0.0047548f),
            floatArrayOf(0.00050294f, -0.0011339f, -0.0012656f, 0.0015967f, -0.0016192f, 0.0019953f, -0.0031893f, -0.0024223f, 0.019171f, 0.0021729f, -0.015308f, 0.0045828f, -0.011531f, -0.0040036f, 0.012852f, 0.0058664f, 0.0094696f, -0.02108f, -0.006931f, 0.012005f, -0.0032722f),
        ),
        sin = arrayOf(
            floatArrayOf(0.059818f, -0.14735f, -0.039003f, 0.16867f, -0.0033448f, -0.054001f, -0.14671f, 0.18723f, 0.083434f, -0.071254f, -0.025159f, -0.060785f, -0.033029f, 0.020416f, 0.050845f, 0.06535f, -0.10893f, 0.00071506f, 0.058587f, 0.0083354f, -0.021719f),
            floatArrayOf(-0.0003565f, -0.0074107f, 0.013444f, -0.00724f, 0.018085f, -0.026928f, 0.0078064f, -0.006007f, 0.014726f, -0.0025959f, -0.00028217f, -0.013313f, -0.010705f, -0.069278f, 0.097483f, -0.000824f, 0.040692f, -0.046715f, 0.019306f, -0.0090763f, -0.0059681f),
            floatArrayOf(0.00037114f, -0.026137f, 0.0083074f, 0.060979f, -0.033529f, -0.011039f, -0.026217f, 0.062849f, -0.045347f, -0.031646f, 0.046887f, 0.025404f, -0.027196f, 0.00465f, -0.0062127f, 0.025134f, -0.047863f, 0.03868f, -0.014694f, 0.024493f, -0.019108f),
            floatArrayOf(0.00071925f, -0.0088326f, 0.010882f, 0.0042763f, 0.0024205f, -0.012327f, 0.0016004f, -0.0039264f, -0.0026553f, -0.0021608f, 0.014385f, -0.012242f, 0.014914f, -0.016568f, 0.028118f, -0.0065072f, 0.0055191f, -0.01303f, 0.018777f, -0.028328f, 0.011121f),
            floatArrayOf(-0.0018483f, -0.0061238f, 0.00034308f, 0.023792f, 0.0070372f, -0.023801f, -0.0029305f, 0.025141f, -0.023287f, -0.031777f, 0.026405f, 0.017805f, -0.0053969f, -0.021111f, 0.011727f, -0.0074683f, -0.013387f, 0.03234f, -0.0042932f, -0.0063071f, 0.00255f),
            floatArrayOf(0.0016118f, -0.0093487f, 0.00035835f, 0.027009f, -0.011485f, -0.0091038f, -0.0052077f, 0.014725f, -0.0081496f, -0.016116f, 0.01256f, -0.0013461f, -0.005545f, 0.021861f, -0.021635f, 0.01655f, -0.012128f, 0.0028969f, -0.004343f, 0.010238f, -0.0095721f),
            floatArrayOf(-0.0018489f, 0.0010272f, 0.0050425f, -0.0035018f, -0.00040367f, -0.0009802f, 0.0035034f, -0.00026293f, 0.00034755f, -0.0072635f, 0.00085921f, 0.0040145f, 0.00037825f, -0.0083877f, 0.0034123f, -0.0090216f, 0.007239f, 0.0044329f, -0.0015042f, 0.00053979f, -0.000041347f),
        ),
        level = floatArrayOf(0.044211f, -0.070232f, -0.034561f, 0.088998f, -0.13806f, 0.087863f, 0.0032418f, 0.012957f, 0.013127f, 0.023461f),
        jump = 0.35408f,
    )

    private val SHEET_Y = Sheet(
        theta = floatArrayOf(0f, -0.10952f, 0.18081f, -2.6162f, -0.24158f, 1.4368f, 0.12756f, -0.26441f, 2.4647f, 0.86248f, -0.17677f, -0.95793f, -0.54547f, 0.23373f, 0.2585f, 0.21108f, -2.1356f, 0.41051f, 2.7625f, -0.24518f, -0.9659f, -0.44571f, -1.0072f, -0.90376f, 0.75438f, 0.71441f, 0.36833f, 0.94794f, -0.68461f, -0.62971f, -0.21064f, 0.39125f, 0.56897f, -0.31642f, -0.066871f, 0.12892f),
        base = floatArrayOf(1.203f, 0.18721f, -0.13737f, -0.12349f, -0.11256f, 0.052771f, 0.088273f, -0.067334f, 0.14882f, 0.042336f, -0.080086f, 0.086554f, 0.077669f, -0.2705f, -0.20866f, 0.01942f, 0.13064f, 0.18567f, 0.12545f, -0.30759f, -0.21482f, 0.028079f, -0.054727f, 0.061121f, -0.22345f, -0.079571f, 0.18951f, 0.10884f),
        cos = arrayOf(
            floatArrayOf(-0.0048394f, 0.017848f, -0.030581f, 0.065747f, -0.010259f, -0.060808f, 0.0067243f, 0.06418f, -0.091907f, -0.077918f, 0.08509f, 0.014718f, -0.1851f, 0.14581f, 0.042215f, 0.042545f, -0.0015849f, -0.015882f, -0.047639f, 0.080332f, -0.032513f),
            floatArrayOf(0.041807f, -0.020044f, -0.058183f, 0.032523f, 0.035559f, 0.015288f, 0.013769f, -0.063945f, 0.013071f, 0.047958f, -0.0059257f, -0.032439f, 0.026304f, 0.0016669f, -0.024551f, -0.046952f, 0.032282f, -0.022386f, -0.0052414f, -0.023235f, 0.025577f),
            floatArrayOf(-0.00018942f, 0.0022915f, -0.0067015f, 0.00074187f, -0.0041788f, 0.0036096f, 0.00045186f, 0.019897f, -0.020511f, 0.0055537f, -0.017845f, 0.0028331f, -0.030668f, 0.037563f, -0.00036998f, 0.0066128f, -0.01134f, 0.028466f, -0.017501f, 0.020435f, -0.008521f),
            floatArrayOf(0.015971f, -0.024336f, -0.031651f, 0.066624f, 0.014144f, -0.037836f, 0.0019526f, -0.01428f, 0.014847f, 0.0076567f, -0.019705f, -0.027894f, 0.019039f, 0.041984f, -0.036546f, -0.015003f, 0.0015635f, 0.017101f, 0.0052167f, -0.0043979f, 0.0097203f),
            floatArrayOf(-0.00031001f, 0.009523f, 0.00067597f, -0.025429f, -0.005348f, 0.02152f, -0.0047033f, 0.0092537f, 0.00047493f, -0.0021053f, 0.013081f, 0.0079786f, -0.038417f, 0.020997f, 0.0015769f, 0.0084303f, -0.0050007f, -0.031052f, -0.019552f, 0.034937f, 0.0039081f),
            floatArrayOf(0.0089941f, -0.014975f, -0.0066681f, 0.022721f, -0.0080731f, -0.0052747f, -0.0046285f, -0.0083369f, 0.017717f, 0.015006f, -0.025624f, -0.027357f, 0.035175f, 0.013225f, -0.011455f, 0.011002f, 0.0062358f, -0.0089106f, 0.016869f, -0.026371f, -0.0059994f),
            floatArrayOf(0.001189f, -0.0035811f, 0.00077807f, 0.0087531f, -0.0040056f, -0.0046073f, 0.0025572f, 0.0072032f, -0.023884f, -0.0038683f, 0.021975f, -0.0060354f, 0.0080857f, 0.017302f, -0.02605f, -0.0061653f, -0.010557f, 0.01021f, 0.0023519f, 0.0026031f, 0.0086408f),
        ),
        sin = arrayOf(
            floatArrayOf(0.11323f, -0.24735f, -0.054701f, 0.21139f, -0.038058f, -0.10319f, -0.061705f, 0.10674f, -0.038049f, -0.065332f, 0.075993f, -0.014318f, 0.2258f, 0.045478f, 0.067177f, -0.14397f, -0.057056f, 0.024356f, -0.05118f, -0.16639f, 0.096872f),
            floatArrayOf(0.004964f, 0.0019732f, 0.038113f, -0.065355f, -0.036719f, 0.041023f, -0.0028021f, -0.054147f, 0.042556f, 0.07286f, -0.05278f, -0.018166f, 0.068606f, -0.045415f, 0.033274f, -0.019523f, 0.041037f, -0.040656f, 0.021453f, -0.048307f, 0.022178f),
            floatArrayOf(0.015136f, -0.058557f, 0.0036333f, 0.086782f, -0.0058727f, -0.031353f, -0.032008f, 0.048006f, 0.015198f, -0.048875f, 0.019667f, -0.016328f, 0.019786f, 0.030339f, -0.068749f, 0.019275f, -0.032684f, 0.023189f, 0.0018412f, 0.029216f, -0.0080353f),
            floatArrayOf(0.0014805f, 0.0029325f, 0.013754f, -0.035317f, -0.015849f, 0.026621f, -0.0030466f, -0.021825f, 0.017376f, 0.017053f, 0.011946f, 0.001212f, 0.013068f, -0.0087018f, -0.0021753f, -0.0090325f, 0.021645f, -0.060465f, -0.0017292f, 0.0029768f, 0.021501f),
            floatArrayOf(0.0030379f, -0.015865f, 0.017022f, 0.0062453f, -0.016459f, 0.01428f, -0.017059f, 0.021327f, 0.0068514f, -0.011573f, 0.0037488f, -0.0038722f, 0.01229f, -0.0097264f, -0.014779f, 0.024779f, -0.012018f, -0.010354f, 0.0024008f, 0.0015104f, -0.0092094f),
            floatArrayOf(0.0016659f, -0.0083234f, 0.0038174f, 0.0085374f, -0.0050119f, -0.0010944f, 0.0037035f, -0.0039298f, -0.011933f, 0.010874f, 0.010065f, -0.0067392f, 0.028493f, -0.00082406f, -0.023804f, -0.013309f, -0.0027939f, -0.0007416f, 0.0072762f, -0.0076602f, 0.014818f),
            floatArrayOf(-0.0035679f, 0.0014232f, 0.009018f, -0.0015143f, -0.0042429f, -0.0010118f, -0.0047543f, 0.012289f, -0.0079745f, -0.017542f, 0.017734f, 0.016112f, -0.019895f, -0.005636f, 0.0055923f, 0.004788f, -0.006345f, 0.00098244f, -0.013605f, 0.015685f, 0.0010923f),
        ),
        level = floatArrayOf(0.091109f, -0.13075f, 0.0062349f, 0.13705f, -0.094348f, 0.1072f, -0.073096f, -0.012802f, -0.015528f, -0.043955f),
        jump = 0.2753f,
    )


    private fun powers(d: Int): Pair<IntArray, IntArray> {
        val i = ArrayList<Int>()
        val j = ArrayList<Int>()
        for (a in 0..d) for (b in 0..d - a) { i += a; j += b }
        return i.toIntArray() to j.toIntArray()
    }
    private val POW_THETA = powers(7)
    private val POW_BASE = powers(6)
    private val POW_AMP = powers(5)
    private val POW_LEVEL = powers(3)

    private fun poly(c: FloatArray, p: Pair<IntArray, IntArray>, x: FloatArray, y: FloatArray): Float {
        var s = 0f
        for (k in c.indices) s += c[k] * x[p.first[k]] * y[p.second[k]]
        return s
    }
    private fun soften(x: Float): Float {
        val a = abs(x)
        return if (a <= 0.94f) x else sign(x) * (0.94f + 0.12f * (1 - exp(-(a - 0.94f) / 0.12f)))
    }
    private fun foldBack(x: Float): Float {
        val u = (((x + 1) % 4) + 4) % 4
        return if (u < 2) u - 1 else 3 - u
    }
    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    /**
     * Each sheet's 17 values (theta, base, level, then cos/sin per harmonic) at a 73x49 grid over [w]x[h], three
     * to a texel in 12 side-by-side tiles. Read raw by the shader through RuntimeShader.setInputBuffer.
     */
    fun field(w: Int, h: Int): BitmapShader {
        val halfS = min(h.toFloat(), w / 1.5f) / 2
        val warpK = 100f / 60
        val farX = SHEET_X.theta[8] + warpK * (1.81f - SHEET_X.theta[8])
        val farY = SHEET_X.theta[1] + warpK * (-1.604f - SHEET_X.theta[1])
        val thetas = listOf(SHEET_X, SHEET_Y).map { f ->
            FloatArray(f.theta.size) { k ->
                val d = POW_THETA.first[k] + POW_THETA.second[k]
                f.theta[k] * if (d <= 1) 1f else warpK
            }
        }
        val px = FloatArray(8); val py = FloatArray(8); val qx = FloatArray(8); val qy = FloatArray(8)
        val v = FloatArray(TILES * 3)
        val out = ShortArray(GW * TILES * GH * 4)
        val one = Half.toHalf(1f)
        for (gy in 0 until GH) for (gx in 0 until GW) {
            val wx = (gx / (GW - 1f) - 0.5f) * w / halfS
            val wy = (gy / (GH - 1f) - 0.5f) * h / halfS
            val cx = soften(wx); val cy = soften(wy)
            val hx = foldBack(wx); val hy = foldBack(wy)
            px[0] = 1f; py[0] = 1f; qx[0] = 1f; qy[0] = 1f
            for (k in 1..7) { px[k] = px[k - 1] * hx; py[k] = py[k - 1] * hy; qx[k] = qx[k - 1] * cx; qy[k] = qy[k - 1] * cy }
            val far = exp(-max(abs(wx - cx), abs(wy - cy)) / 1.2f)
            val drift = (1 - far) * 0.16f * (sin(0.61f * wx + 1.3f) + sin(0.47f * wy + 0.4f))
            val zone = smooth(-1.3f, -1f, cy) * (1 - smooth(1f, 1.3f, cy))
            listOf(SHEET_X, SHEET_Y).forEachIndexed { s, f ->
                val o = s * 18
                val tc = thetas[s]
                val th = poly(tc, POW_THETA, qx, qy)
                v[o] = tc[0] + farX * wx + farY * wy + (th - tc[0] - farX * cx - farY * cy) * far
                v[o + 1] = f.base[0] + (poly(f.base, POW_BASE, px, py) - f.base[0]) * far + drift
                v[o + 2] = f.level[0] + (poly(f.level, POW_LEVEL, px, py) - f.level[0]) * far
                for (m in 0 until 7) {
                    v[o + 3 + 2 * m] = (f.cos[m][0] + (poly(f.cos[m], POW_AMP, px, py) - f.cos[m][0]) * far) * zone
                    v[o + 4 + 2 * m] = (f.sin[m][0] + (poly(f.sin[m], POW_AMP, px, py) - f.sin[m][0]) * far) * zone
                }
            }
            for (t in 0 until TILES) {
                val i = ((gy * GW * TILES) + t * GW + gx) * 4
                out[i] = Half.toHalf(v[t * 3]); out[i + 1] = Half.toHalf(v[t * 3 + 1]); out[i + 2] = Half.toHalf(v[t * 3 + 2]); out[i + 3] = one
            }
        }
        val bitmap = Bitmap.createBitmap(GW * TILES, GH, Bitmap.Config.RGBA_F16, true, ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB))
        bitmap.copyPixelsFromBuffer(ShortBuffer.wrap(out))
        return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (android.os.Build.VERSION.SDK_INT >= 33) filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }

    const val SOURCE = """
uniform float2 resolution;
uniform float time;
uniform shader field;

const float TAU = 6.2831853;
const float GW = 73.0;
const float GH = 49.0;
const float EDGE = 0.022;
const float RIM = 1.6666667;

float3 tile(float t, float2 g) { return field.eval(float2(t * GW + g.x + 0.5, g.y + 0.5)).rgb; }
float2 turn(float2 h, float2 e) { return float2(h.x * e.x - h.y * e.y, h.x * e.y + h.y * e.x); }
float tanhOf(float x) { return 1.0 - 2.0 / (exp(2.0 * clamp(x, -12.0, 12.0)) + 1.0); }

// One sheet's palette index: the fitted ripple, with a hard jump of the palette across its edge.
float sheet(float b, float2 g, float jump) {
    float3 t0 = tile(b, g); float3 t1 = tile(b + 1.0, g); float3 t2 = tile(b + 2.0, g);
    float3 t3 = tile(b + 3.0, g); float3 t4 = tile(b + 4.0, g); float3 t5 = tile(b + 5.0, g);
    float tau = t0.x + time;
    float2 e = float2(cos(TAU * tau), sin(TAU * tau));
    float2 h = e;
    float R = dot(t1.xy, h);
    h = turn(h, e); R += dot(float2(t1.z, t2.x), h);
    h = turn(h, e); R += dot(t2.yz, h);
    h = turn(h, e); R += dot(t3.xy, h);
    h = turn(h, e); R += dot(float2(t3.z, t4.x), h);
    h = turn(h, e); R += dot(t4.yz, h);
    h = turn(h, e); R += dot(t5.xy, h);
    return t0.y + time + R + jump * RIM * tanhOf((R - t0.z) / EDGE);
}

float3 stop(float k) {
    if (k < 0.5) return float3(0.5333, 0.1176, 0.0039);
    else if (k < 1.5) return float3(0.8235, 0.2392, 0.0314);
    else if (k < 2.5) return float3(0.9765, 0.4784, 0.0078);
    else if (k < 3.5) return float3(0.7216, 0.9451, 0.1882);
    else if (k < 4.5) return float3(0.5451, 0.9882, 0.8353);
    else if (k < 5.5) return float3(0.4118, 0.8431, 0.9882);
    else if (k < 6.5) return float3(0.0706, 0.7451, 0.9725);
    else if (k < 7.5) return float3(0.0275, 0.4627, 0.9686);
    else if (k < 8.5) return float3(0.2549, 0.0588, 0.8196);
    return float3(0.4314, 0.0118, 0.2902);
}

float3 pal(float i) {
    float x = fract(i - 0.80833) * 10.0;
    float a = floor(x);
    return mix(stop(a), stop(mod(a + 1.0, 10.0)), x - a);
}

float up(float f, float at) { return clamp((f - at) / 0.6 + 0.5, 0.0, 1.0); }

float h31(float3 p) {
    p = fract(p * float3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

half4 main(float2 p) {
    float2 g = clamp(p / resolution, 0.0, 1.0) * float2(GW - 1.0, GH - 1.0);
    float3 cx = pal(sheet(0.0, g, 0.35408));
    float3 cy = pal(sheet(6.0, g, 0.2753));
    float3 col = mix(cx, cy, 0.5);
    // The comb: rows keep their own sheet's light over shared colour, and swap at the half loop.
    float f = fract(time) * 24.0;
    float comb = up(f, 0.5) - up(f, 9.5) - up(f, 12.5) + up(f, 21.5);
    float unitS = min(resolution.y, resolution.x / 1.5);
    float pitch = max(2.0, 2.0 * floor(0.002 * unitS + 0.25));
    float row = fract(p.y / pitch) < 0.5 ? 1.0 : -1.0;
    col += row * comb * 0.5 * dot(cx - cy, float3(0.299, 0.587, 0.114));
    float n = h31(float3(floor(p / 2.0), mod(floor(time * 24.0), 512.0)));
    col += (fract(n * float3(1.0, 57.31, 113.77)) - 0.5) * 0.132;
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
}
