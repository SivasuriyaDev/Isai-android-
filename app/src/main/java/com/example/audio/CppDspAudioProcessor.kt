package com.example.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

@OptIn(UnstableApi::class)
class CppDspAudioProcessor : BaseAudioProcessor() {

    private var channels = 2
    private var encoding = C.ENCODING_INVALID

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supportedEncoding = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat.encoding
            else -> throw UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.channelCount > 2) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        channels = inputAudioFormat.channelCount
        encoding = supportedEncoding
        NativeDspBridge.configure(inputAudioFormat.sampleRate, channels)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val outBuf = replaceOutputBuffer(remaining)
        outBuf.put(inputBuffer)
        outBuf.flip()

        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = bytesPerSample * channels
        val frameCount = remaining / frameSize

        if (frameCount > 0 && outBuf.isDirect) {
            if (encoding == C.ENCODING_PCM_FLOAT) {
                NativeDspBridge.processFloatDirect(outBuf, 0, frameCount, channels)
            } else {
                NativeDspBridge.processInt16Direct(outBuf, 0, frameCount, channels)
            }
        }
    }

    override fun onFlush() {
        NativeDspBridge.reset()
    }

    override fun onReset() {
        NativeDspBridge.reset()
    }
}
