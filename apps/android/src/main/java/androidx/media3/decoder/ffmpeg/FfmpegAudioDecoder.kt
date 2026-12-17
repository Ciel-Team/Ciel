/*
 * Copyright (C) 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Ported to Kotlin by Ciel from androidx/media 1.11.0
 * (libraries/decoder_ffmpeg); there is no published artifact of the FFmpeg
 * extension, and the native half is built from librempeg by
 * shared/native/ffmpeg/build.sh.
 */
package androidx.media3.decoder.ffmpeg

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.SimpleDecoderOutputBuffer
import java.nio.ByteBuffer

@UnstableApi
@Suppress("UNCHECKED_CAST")
class FfmpegAudioDecoder(
    format: Format,
    numInputBuffers: Int,
    numOutputBuffers: Int,
    initialInputBufferSize: Int,
    outputFloat: Boolean,
) : SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, FfmpegDecoderException>(
    arrayOfNulls<DecoderInputBuffer>(numInputBuffers) as Array<DecoderInputBuffer>,
    arrayOfNulls<SimpleDecoderOutputBuffer>(numOutputBuffers) as Array<SimpleDecoderOutputBuffer>,
) {
    private val codecName: String
    private val extraData: ByteArray?
    val encoding: Int
    private var outputBufferSize: Int
    private var nativeContext: Long
    private var hasOutputFormat = false

    @Volatile var channelCount = 0
        private set

    @Volatile var sampleRate = 0
        private set

    init {
        if (!FfmpegLibrary.isAvailable()) throw FfmpegDecoderException("Failed to load decoder native libraries.")
        val mimeType = checkNotNull(format.sampleMimeType)
        codecName = checkNotNull(FfmpegLibrary.getCodecName(mimeType))
        extraData = getExtraData(mimeType, format.initializationData)
        encoding = if (outputFloat) C.ENCODING_PCM_FLOAT else C.ENCODING_PCM_16BIT
        outputBufferSize = if (outputFloat) INITIAL_OUTPUT_BUFFER_SIZE_32BIT else INITIAL_OUTPUT_BUFFER_SIZE_16BIT
        nativeContext = ffmpegInitialize(codecName, extraData, outputFloat, format.sampleRate, format.channelCount)
        if (nativeContext == 0L) throw FfmpegDecoderException("Initialization failed.")
        setInitialInputBufferSize(initialInputBufferSize)
    }

    override fun getName(): String = "ffmpeg" + FfmpegLibrary.getVersion() + "-" + codecName

    override fun createInputBuffer(): DecoderInputBuffer =
        DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT, FfmpegLibrary.getInputBufferPaddingSize())

    override fun createOutputBuffer(): SimpleDecoderOutputBuffer = SimpleDecoderOutputBuffer { releaseOutputBuffer(it) }

    override fun createUnexpectedDecodeException(error: Throwable): FfmpegDecoderException =
        FfmpegDecoderException("Unexpected decode error", error)

    override fun decode(
        inputBuffer: DecoderInputBuffer,
        outputBuffer: SimpleDecoderOutputBuffer,
        reset: Boolean,
    ): FfmpegDecoderException? {
        if (reset) {
            nativeContext = ffmpegReset(nativeContext, extraData)
            if (nativeContext == 0L) return FfmpegDecoderException("Error resetting (see logcat).")
        }
        val inputData = Util.castNonNull(inputBuffer.data)
        val inputSize = inputData.limit()
        val outputData = outputBuffer.init(inputBuffer.timeUs, outputBufferSize)
        val result = ffmpegDecode(nativeContext, inputData, inputSize, outputBuffer, outputData, outputBufferSize)
        when (result) {
            AUDIO_DECODER_ERROR_OTHER -> return FfmpegDecoderException("Error decoding (see logcat).")
            AUDIO_DECODER_ERROR_INVALID_DATA, 0 -> {
                outputBuffer.shouldBeSkipped = true
                return null
            }
        }
        if (!hasOutputFormat) {
            channelCount = ffmpegGetChannelCount(nativeContext)
            sampleRate = ffmpegGetSampleRate(nativeContext)
            if (sampleRate == 0 && codecName == "alac") {
                val data = checkNotNull(extraData)
                val parsable = ParsableByteArray(data)
                parsable.position = data.size - 4
                sampleRate = parsable.readUnsignedIntToInt()
            }
            hasOutputFormat = true
        }
        val decoded = checkNotNull(outputBuffer.data)
        decoded.position(0)
        decoded.limit(result)
        return null
    }

    @Suppress("unused")
    private fun growOutputBuffer(outputBuffer: SimpleDecoderOutputBuffer, requiredSize: Int): ByteBuffer {
        outputBufferSize = requiredSize
        return outputBuffer.grow(requiredSize)
    }

    override fun release() {
        super.release()
        ffmpegRelease(nativeContext)
        nativeContext = 0
    }

    private external fun ffmpegInitialize(
        codecName: String,
        extraData: ByteArray?,
        outputFloat: Boolean,
        rawSampleRate: Int,
        rawChannelCount: Int,
    ): Long

    private external fun ffmpegDecode(
        context: Long,
        inputData: ByteBuffer,
        inputSize: Int,
        decoderOutputBuffer: SimpleDecoderOutputBuffer,
        outputData: ByteBuffer,
        outputSize: Int,
    ): Int

    private external fun ffmpegGetChannelCount(context: Long): Int

    private external fun ffmpegGetSampleRate(context: Long): Int

    private external fun ffmpegReset(context: Long, extraData: ByteArray?): Long

    private external fun ffmpegRelease(context: Long)

    private companion object {
        const val INITIAL_OUTPUT_BUFFER_SIZE_16BIT = 65535
        const val INITIAL_OUTPUT_BUFFER_SIZE_32BIT = INITIAL_OUTPUT_BUFFER_SIZE_16BIT * 2
        const val AUDIO_DECODER_ERROR_INVALID_DATA = -1
        const val AUDIO_DECODER_ERROR_OTHER = -2
        val FLAC_STREAM_MARKER = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())
        const val FLAC_METADATA_TYPE_STREAM_INFO = 0
        const val FLAC_METADATA_BLOCK_HEADER_SIZE = 4
        const val FLAC_STREAM_INFO_DATA_SIZE = 34

        fun getExtraData(mimeType: String, initializationData: List<ByteArray>): ByteArray? = when (mimeType) {
            MimeTypes.AUDIO_AAC, MimeTypes.AUDIO_OPUS -> initializationData[0]
            MimeTypes.AUDIO_ALAC -> getAlacExtraData(initializationData)
            MimeTypes.AUDIO_VORBIS -> getVorbisExtraData(initializationData)
            MimeTypes.AUDIO_FLAC -> getFlacExtraData(initializationData)
            else -> null
        }

        fun getAlacExtraData(initializationData: List<ByteArray>): ByteArray {
            val magicCookie = initializationData[0]
            val alacAtomLength = 12 + magicCookie.size
            val alacAtom = ByteBuffer.allocate(alacAtomLength)
            alacAtom.putInt(alacAtomLength)
            alacAtom.putInt(0x616c6163)
            alacAtom.putInt(0)
            alacAtom.put(magicCookie, 0, magicCookie.size)
            return alacAtom.array()
        }

        fun getVorbisExtraData(initializationData: List<ByteArray>): ByteArray {
            val header0 = initializationData[0]
            val header1 = initializationData[1]
            val extraData = ByteArray(header0.size + header1.size + 6)
            extraData[0] = (header0.size shr 8).toByte()
            extraData[1] = (header0.size and 0xFF).toByte()
            System.arraycopy(header0, 0, extraData, 2, header0.size)
            extraData[header0.size + 2] = 0
            extraData[header0.size + 3] = 0
            extraData[header0.size + 4] = (header1.size shr 8).toByte()
            extraData[header0.size + 5] = (header1.size and 0xFF).toByte()
            System.arraycopy(header1, 0, extraData, header0.size + 6, header1.size)
            return extraData
        }

        fun getFlacExtraData(initializationData: List<ByteArray>): ByteArray? =
            initializationData.firstNotNullOfOrNull(::extractFlacStreamInfo)

        fun extractFlacStreamInfo(data: ByteArray): ByteArray? {
            val offset = if (arrayStartsWith(data, FLAC_STREAM_MARKER)) FLAC_STREAM_MARKER.size else 0
            if (data.size - offset == FLAC_STREAM_INFO_DATA_SIZE) {
                return data.copyOfRange(offset, offset + FLAC_STREAM_INFO_DATA_SIZE)
            }
            if (data.size >= offset + FLAC_METADATA_BLOCK_HEADER_SIZE) {
                val type = data[offset].toInt() and 0x7F
                val length = ((data[offset + 1].toInt() and 0xFF) shl 16) or
                    ((data[offset + 2].toInt() and 0xFF) shl 8) or
                    (data[offset + 3].toInt() and 0xFF)
                val start = offset + FLAC_METADATA_BLOCK_HEADER_SIZE
                if (type == FLAC_METADATA_TYPE_STREAM_INFO &&
                    length == FLAC_STREAM_INFO_DATA_SIZE &&
                    data.size >= start + FLAC_STREAM_INFO_DATA_SIZE
                ) {
                    return data.copyOfRange(start, start + FLAC_STREAM_INFO_DATA_SIZE)
                }
            }
            return null
        }

        fun arrayStartsWith(data: ByteArray, prefix: ByteArray): Boolean {
            if (data.size < prefix.size) return false
            return prefix.indices.all { data[it] == prefix[it] }
        }
    }
}
