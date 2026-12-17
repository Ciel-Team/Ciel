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
 * shared/native/ffmpeg/build.sh. One change: AC-4 maps to
 * librempeg's "ac4" decoder in getCodecName.
 */
package androidx.media3.decoder.ffmpeg

import androidx.media3.common.C
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.LibraryLoader
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi

@UnstableApi
object FfmpegLibrary {
    private const val TAG = "FfmpegLibrary"

    private val LOADER = object : LibraryLoader("ffmpegJNI") {
        override fun loadLibrary(name: String) {
            System.loadLibrary(name)
        }
    }

    private var version: String? = null
    private var inputBufferPaddingSize = C.LENGTH_UNSET

    init {
        MediaLibraryInfo.registerModule("media3.decoder.ffmpeg")
    }

    @JvmStatic
    fun setLibraries(vararg libraries: String) {
        LOADER.setLibraries(*libraries)
    }

    @JvmStatic
    fun isAvailable(): Boolean = LOADER.isAvailable

    @JvmStatic
    fun getVersion(): String? {
        if (!isAvailable()) return null
        return version ?: ffmpegGetVersion().also { version = it }
    }

    @JvmStatic
    fun getInputBufferPaddingSize(): Int {
        if (!isAvailable()) return C.LENGTH_UNSET
        if (inputBufferPaddingSize == C.LENGTH_UNSET) inputBufferPaddingSize = ffmpegGetInputBufferPaddingSize()
        return inputBufferPaddingSize
    }

    @JvmStatic
    fun supportsFormat(mimeType: String): Boolean {
        if (!isAvailable()) return false
        val codecName = getCodecName(mimeType) ?: return false
        if (!ffmpegHasDecoder(codecName)) {
            Log.w(TAG, "No $codecName decoder available. Check the FFmpeg build configuration.")
            return false
        }
        return true
    }

    @JvmStatic
    internal fun getCodecName(mimeType: String): String? = when (mimeType) {
        MimeTypes.AUDIO_AAC -> "aac"
        MimeTypes.AUDIO_MPEG, MimeTypes.AUDIO_MPEG_L1, MimeTypes.AUDIO_MPEG_L2 -> "mp3"
        MimeTypes.AUDIO_AC3 -> "ac3"
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "eac3"
        MimeTypes.AUDIO_TRUEHD -> "truehd"
        MimeTypes.AUDIO_AC4 -> "ac4"
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_EXPRESS, MimeTypes.AUDIO_DTS_HD -> "dca"
        MimeTypes.AUDIO_VORBIS -> "vorbis"
        MimeTypes.AUDIO_OPUS -> "opus"
        MimeTypes.AUDIO_AMR_NB -> "amrnb"
        MimeTypes.AUDIO_AMR_WB -> "amrwb"
        MimeTypes.AUDIO_FLAC -> "flac"
        MimeTypes.AUDIO_ALAC -> "alac"
        MimeTypes.AUDIO_MLAW -> "pcm_mulaw"
        MimeTypes.AUDIO_ALAW -> "pcm_alaw"
        MimeTypes.VIDEO_H264 -> "h264"
        MimeTypes.VIDEO_H265 -> "hevc"
        else -> null
    }

    @JvmStatic
    private external fun ffmpegGetVersion(): String

    @JvmStatic
    private external fun ffmpegGetInputBufferPaddingSize(): Int

    @JvmStatic
    private external fun ffmpegHasDecoder(codecName: String): Boolean
}
