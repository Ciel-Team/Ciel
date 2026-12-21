package app.ciel.haze.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import app.ciel.haze.data.intelligence.SemanticScorer
import app.ciel.haze.playback.smart.OrtNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.LongBuffer
import java.text.Normalizer
import kotlin.math.sqrt

/** Scores Playlist Studio's searches against the prompt with MiniLM; null (rule ranking only) until the model and AI engine are on the device. */
object TextEmbedder : SemanticScorer {

    private var session: OrtSession? = null
    private var tokenizer: WordPiece? = null

    override suspend fun scores(prompt: String, texts: List<String>): FloatArray? = withContext(Dispatchers.Default) {
        synchronized(this@TextEmbedder) {
            if (!open()) return@withContext null
            val target = embed(prompt)
            FloatArray(texts.size) { i -> dot(target, embed(texts[i])) }
        }
    }

    private fun open(): Boolean {
        val model = AiModels.file(AiModels.Id.TEXT_EMBEDDING, "minilm-l6-v2-int8.onnx")
        val vocab = AiModels.file(AiModels.Id.TEXT_EMBEDDING, "minilm-vocab.txt")
        if (model == null || vocab == null) { close(); return false }
        if (session != null) return true
        if (!OrtNative.ready()) return false
        tokenizer = WordPiece(vocab.readLines())
        session = OrtEnvironment.getEnvironment().createSession(model.absolutePath, OrtSession.SessionOptions())
        return true
    }

    private fun close() {
        runCatching { session?.close() }
        session = null
        tokenizer = null
    }

    private fun embed(text: String): FloatArray {
        val ids = tokenizer!!.encode(text)
        val env = OrtEnvironment.getEnvironment()
        val shape = longArrayOf(1, ids.size.toLong())
        val inputs = mapOf(
            "input_ids" to OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape),
            "attention_mask" to OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1 }), shape),
            "token_type_ids" to OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size)), shape),
        )
        try {
            session!!.run(inputs).use { out ->
                val hidden = (out.get(0) as OnnxTensor).floatBuffer
                val dim = hidden.remaining() / ids.size
                // Mean-pool the tokens, then L2-normalise, as all-MiniLM-L6-v2 was trained.
                val v = FloatArray(dim)
                for (t in ids.indices) for (d in 0 until dim) v[d] += hidden.get(t * dim + d)
                val norm = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().takeIf { it > 0f } ?: 1f
                return FloatArray(dim) { v[it] / norm }
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float { var s = 0f; for (i in a.indices) s += a[i] * b[i]; return s }
}

/** BERT uncased WordPiece, matching the vocabulary MiniLM was exported with. */
internal class WordPiece(vocab: List<String>) {
    private val ids = vocab.withIndex().associate { (i, w) -> w to i.toLong() }
    private val unk = ids.getValue("[UNK]")
    private val cls = ids.getValue("[CLS]")
    private val sep = ids.getValue("[SEP]")

    fun encode(text: String, maxTokens: Int = 128): LongArray {
        val out = ArrayList<Long>()
        out += cls
        for (word in words(text)) {
            out += piece(word)
            if (out.size >= maxTokens - 1) break
        }
        return (out.take(maxTokens - 1) + sep).toLongArray()
    }

    private fun words(text: String): List<String> {
        val clean = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        val sb = StringBuilder()
        for (c in clean) when {
            Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
            c == '\u0000' || c == '\uFFFD' || (Character.isISOControl(c) && !c.isWhitespace()) -> Unit
            c.isWhitespace() -> sb.append(' ')
            isPunctuation(c) || isCjk(c) -> sb.append(' ').append(c).append(' ')
            else -> sb.append(c)
        }
        return sb.split(' ').filter { it.isNotEmpty() }
    }

    private fun piece(word: String): List<Long> {
        if (word.length > 100) return listOf(unk)
        val pieces = ArrayList<Long>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var found: Long? = null
            while (start < end) {
                found = ids[(if (start > 0) "##" else "") + word.substring(start, end)]
                if (found != null) break
                end--
            }
            if (found == null) return listOf(unk)
            pieces += found
            start = end
        }
        return pieces
    }

    private fun isPunctuation(c: Char): Boolean =
        c.code in 33..47 || c.code in 58..64 || c.code in 91..96 || c.code in 123..126 ||
            Character.getType(c).toByte() in PUNCTUATION

    private fun isCjk(c: Char): Boolean = c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF || c.code in 0xF900..0xFAFF

    private companion object {
        val PUNCTUATION = setOf(
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
            Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
            Character.OTHER_PUNCTUATION,
        )
    }
}
