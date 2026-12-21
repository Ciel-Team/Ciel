package app.ciel.haze

import app.ciel.haze.ai.WordPiece
import org.junit.Assert.assertEquals
import org.junit.Test

class WordPieceTest {

    // Expected pieces come from Hugging Face's BertWordPieceTokenizer on the real MiniLM vocabulary.
    private val vocab = listOf(
        "[PAD]", "[UNK]", "[CLS]", "[SEP]", "chill", "lo", "-", "fi", "beats", "for", "studying",
        "cafe", "rainy", "rain", "day", "jazz", "!", "beyonce", "x", "##q", "##z", "##v", "##p", "##pl", "##k",
    )
    private val tokenizer = WordPiece(vocab)

    private fun pieces(text: String) = tokenizer.encode(text).map { vocab[it.toInt()] }

    @Test fun splitsPunctuationAndLowercases() =
        assertEquals(listOf("[CLS]", "chill", "lo", "-", "fi", "beats", "for", "studying", "[SEP]"), pieces("Chill lo-fi beats for studying"))

    @Test fun stripsAccentsAndPrefersLongestPiece() =
        assertEquals(listOf("[CLS]", "cafe", "rainy", "-", "day", "jazz", "!", "[SEP]"), pieces("Café rainy-day jazz!"))

    @Test fun breaksUnknownWordsIntoSubwords() =
        assertEquals(listOf("[CLS]", "beyonce", "x", "##q", "##z", "##v", "##pl", "##k", "[SEP]"), pieces("Beyoncé xqzvplk"))

    @Test fun unknownWhenNoPieceFits() =
        assertEquals(listOf("[CLS]", "[UNK]", "[SEP]"), pieces("zebra"))

    @Test fun truncatesToLimit() =
        assertEquals(5, tokenizer.encode("chill chill chill chill chill chill", maxTokens = 5).size)
}
