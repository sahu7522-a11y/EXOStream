package com.exo.stream.playback

import android.content.Context
import android.media.audiofx.Visualizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Provides smooth, clean-audio reactive visualizer bars for Black-Screen Audio Mode.
 * Uses Android's read-only Visualizer tap on ExoPlayer's audioSessionId when RECORD_AUDIO is granted
 * (never alters or muffles audio output). Falls back gracefully to a smooth harmonic animation
 * when permission is unavailable or during WebView playback.
 */
class AudioVisualizerEngine(private val context: Context) {

    private val barCount = 36
    private val smoothedBars = FloatArray(barCount) { 0.08f }
    private val _levels = MutableStateFlow(List(barCount) { 0.08f })
    val levels: StateFlow<List<Float>> = _levels.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var visualizer: Visualizer? = null
    private var fallbackJob: Job? = null
    private var attachedSessionId: Int = -1
    private var usingRealVisualizer = false

    fun attach(audioSessionId: Int, isPlaying: Boolean) {
        if (!isPlaying) {
            release()
            _levels.value = List(barCount) { 0.05f }
            return
        }

        if (audioSessionId > 0 && audioSessionId == attachedSessionId && usingRealVisualizer) {
            return
        }

        release()
        attachedSessionId = audioSessionId

        val realStarted = if (audioSessionId > 0) {
            runCatching {
                val viz = Visualizer(audioSessionId).apply {
                    captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(512)
                    setDataCaptureListener(
                        object : Visualizer.OnDataCaptureListener {
                            override fun onWaveFormDataCapture(
                                visualizer: Visualizer?,
                                waveform: ByteArray?,
                                samplingRate: Int
                            ) = Unit

                            override fun onFftDataCapture(
                                visualizer: Visualizer?,
                                fft: ByteArray?,
                                samplingRate: Int
                            ) {
                                if (fft == null || fft.size < 4) return
                                val bars = MutableList(barCount) { 0.06f }
                                val usableBins = (fft.size / 2).coerceAtLeast(1)
                                for (i in 0 until barCount) {
                                    val binIndex = ((i * usableBins) / barCount).coerceIn(1, usableBins - 1)
                                    val re = fft.getOrElse(binIndex * 2) { 0 }.toFloat()
                                    val im = fft.getOrElse(binIndex * 2 + 1) { 0 }.toFloat()
                                    val mag = hypot(re.toDouble(), im.toDouble()).toFloat()
                                    val normalized = (mag / 64f).coerceIn(0.06f, 1.0f)
                                    val smoothed = smoothedBars[i] * 0.45f + normalized * 0.55f
                                    smoothedBars[i] = smoothed
                                    bars[i] = smoothed
                                }
                                _levels.value = bars
                            }
                        },
                        Visualizer.getMaxCaptureRate() / 2,
                        false,
                        true
                    )
                    enabled = true
                }
                visualizer = viz
                true
            }.getOrDefault(false)
        } else false

        usingRealVisualizer = realStarted
        if (!realStarted) {
            startHarmonicFallback()
        }
    }

    private fun startHarmonicFallback() {
        fallbackJob?.cancel()
        fallbackJob = scope.launch {
            var tick = 0.0
            while (isActive) {
                tick += 0.14
                val bars = List(barCount) { idx ->
                    val centerDist = abs(idx - (barCount / 2f)) / (barCount / 2f)
                    val envelope = (1f - centerDist * 0.62f).coerceIn(0.25f, 1f)
                    val wave1 = (sin(tick + idx * 0.42) * 0.5 + 0.5).toFloat()
                    val wave2 = (sin(tick * 1.7 - idx * 0.27) * 0.5 + 0.5).toFloat()
                    val combined = (0.12f + (wave1 * 0.52f + wave2 * 0.36f) * envelope).coerceIn(0.08f, 0.96f)
                    combined
                }
                _levels.value = bars
                delay(45L)
            }
        }
    }

    fun release() {
        fallbackJob?.cancel()
        fallbackJob = null
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        usingRealVisualizer = false
        attachedSessionId = -1
    }
}
