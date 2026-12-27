package com.example.system

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Curated pleasant focus music & natural soothing soundscapes synthesized in real-time
 * at 44.1 kHz stereo with warm low-pass damping and stereo ambient reverb.
 */
enum class FocusSoundTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String
) {
    PIANO_NIGHT(
        id = "piano_night",
        title = "星夜钢琴",
        subtitle = "柔和电钢分解和弦 · 深夜治愈",
        category = "音乐"
    ),
    MUSIC_BOX(
        id = "music_box",
        title = "月光八音盒",
        subtitle = "清澈晶透三拍旋律 · 静谧陪伴",
        category = "音乐"
    ),
    ZEN_CHIMES(
        id = "zen_chimes",
        title = "空谷颂钵",
        subtitle = "温润泛音共鸣风铃 · 深度心流",
        category = "冥想"
    ),
    WARM_RAIN(
        id = "warm_rain",
        title = "深夜细雨",
        subtitle = "柔滤暖雨檐下落滴 · 隔绝喧嚣",
        category = "自然"
    ),
    OCEAN_WAVES(
        id = "ocean_waves",
        title = "潮汐海风",
        subtitle = "缓浪呼吸立体潮声 · 放空舒压",
        category = "自然"
    );

    companion object {
        fun fromId(id: String?): FocusSoundTrack =
            entries.firstOrNull { it.id == id } ?: PIANO_NIGHT
    }
}

/**
 * High-quality 44.1 kHz Stereo real-time DSP Soundscape Engine.
 * - Zero external audio files required, zero GC allocations in inner audio loop.
 * - Warm stereo damped feedback delay reverb for lush spacious sound.
 * - Click-free fade-in, fade-out, and seamless live track crossfading.
 */
class FocusSoundscapeEngine {

    private class RenderSession(
        @Volatile var running: Boolean = true,
        @Volatile var audioTrack: AudioTrack? = null,
        val trackLock: Any = Any(),
        var released: Boolean = false
    )

    private val lifecycleLock = Any()

    @Volatile
    private var requestedTrack: FocusSoundTrack = FocusSoundTrack.PIANO_NIGHT

    @Volatile
    private var targetVolume: Float = 0.72f

    @Volatile
    private var duckFactor: Float = 1f

    private var thread: Thread? = null

    @Volatile
    private var activeSession: RenderSession? = null

    fun setTrack(track: FocusSoundTrack) {
        requestedTrack = track
    }

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun setDuckFactor(factor: Float) {
        duckFactor = factor.coerceIn(0f, 1f)
    }

    fun start(track: FocusSoundTrack): Boolean = synchronized(lifecycleLock) {
        requestedTrack = track
        if (activeSession?.running == true && thread?.isAlive == true) return@synchronized true
        detachAndStopAsyncLocked()
        var audioTrack: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAMES_PER_BUFFER * 4)

            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val session = RenderSession(running = true, audioTrack = audioTrack)
            audioTrack.play()
            activeSession = session

            thread = Thread {
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
                renderLoop(session, audioTrack)
            }.apply {
                isDaemon = true
                name = "ShichengSoundscape"
                start()
            }
            true
        } catch (_: Throwable) {
            activeSession = null
            runCatching { audioTrack?.stop() }
            runCatching { audioTrack?.release() }
            false
        }
    }

    fun stop() = synchronized(lifecycleLock) {
        detachAndStopAsyncLocked()
    }

    private fun detachAndStopAsyncLocked() {
        val session = activeSession
        activeSession = null
        val t = thread
        thread = null
        if (session == null && t == null) return
        session?.running = false
        val track = session?.audioTrack
        session?.audioTrack = null
        t?.interrupt()
        if (session != null && track != null) {
            // Unblock AudioTrack.write() off the caller thread (often Main) so UI never stalls
            Thread {
                synchronized(session.trackLock) {
                    if (!session.released) {
                        runCatching { track.pause() }
                        runCatching { track.flush() }
                        runCatching { track.stop() }
                    }
                }
            }.apply {
                isDaemon = true
                name = "ShichengSoundscapeStop"
                start()
            }
        }
    }

    private fun renderLoop(session: RenderSession, audioTrack: AudioTrack) {
        val pcm = ShortArray(FRAMES_PER_BUFFER * 2)
        val reverb = WarmStereoReverb()
        var activeTrack = requestedTrack
        var generator: TrackSynthesizer = createSynthesizer(activeTrack)

        // Smooth fade-in, click-free track switching envelope, and real-time smoothed volume
        var gain = 0f
        var smoothVol = targetVolume
        var fadingOutForSwitch = false
        val fadeInStep = 1f / (SAMPLE_RATE * 0.55f)
        val fadeOutStep = 1f / (SAMPLE_RATE * 0.18f)

        try {
            while (session.running && !Thread.currentThread().isInterrupted) {
                val desired = requestedTrack
                if (desired == activeTrack && fadingOutForSwitch) {
                    fadingOutForSwitch = false
                } else if (desired != activeTrack && !fadingOutForSwitch) {
                    fadingOutForSwitch = true
                }
                val desiredVol = targetVolume * duckFactor

                var idx = 0
                for (frame in 0 until FRAMES_PER_BUFFER) {
                    if (fadingOutForSwitch) {
                        val latest = requestedTrack
                        if (latest == activeTrack) {
                            fadingOutForSwitch = false
                        } else {
                            gain -= fadeOutStep
                            if (gain <= 0f) {
                                gain = 0f
                                if (latest != activeTrack) {
                                    activeTrack = latest
                                    generator = createSynthesizer(latest)
                                    reverb.clear()
                                }
                                fadingOutForSwitch = false
                            }
                        }
                    } else if (gain < 1f) {
                        gain = (gain + fadeInStep).coerceAtMost(1f)
                    }
                    smoothVol += (desiredVol - smoothVol) * 0.0025f

                    generator.nextStereoSample()
                    val dryL = generator.outL
                    val dryR = generator.outR

                    reverb.process(dryL, dryR, generator.reverbWet)
                    val totalGain = gain * MASTER_GAIN * smoothVol
                    val mixedL = fastTanh(reverb.outL * totalGain)
                    val mixedR = fastTanh(reverb.outR * totalGain)

                    pcm[idx++] = (mixedL * 30500f).toInt().coerceIn(-32767, 32767).toShort()
                    pcm[idx++] = (mixedR * 30500f).toInt().coerceIn(-32767, 32767).toShort()
                }
                if (!session.running) break
                val written = audioTrack.write(pcm, 0, pcm.size)
                if (written < 0) break
            }
        } catch (_: Throwable) {
        } finally {
            session.running = false
            session.audioTrack = null
            if (activeSession === session) {
                activeSession = null
            }
            synchronized(session.trackLock) {
                if (!session.released) {
                    session.released = true
                    runCatching { audioTrack.stop() }
                    runCatching { audioTrack.release() }
                }
            }
        }
    }

    private fun createSynthesizer(track: FocusSoundTrack): TrackSynthesizer = when (track) {
        FocusSoundTrack.PIANO_NIGHT -> StarryPianoSynthesizer()
        FocusSoundTrack.MUSIC_BOX -> MoonlightMusicBoxSynthesizer()
        FocusSoundTrack.ZEN_CHIMES -> ZenSingingBowlSynthesizer()
        FocusSoundTrack.WARM_RAIN -> WarmNightRainSynthesizer()
        FocusSoundTrack.OCEAN_WAVES -> OceanTideSynthesizer()
    }

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val FRAMES_PER_BUFFER = 1024
        private const val MASTER_GAIN = 0.85f
        private const val TWO_PI = 2.0 * PI

        private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

        private fun fastTanh(x: Float): Float {
            if (x <= -3f) return -1f
            if (x >= 3f) return 1f
            val x2 = x * x
            return x * (27f + x2) / (27f + 9f * x2)
        }
    }

    private interface TrackSynthesizer {
        val reverbWet: Float
        var outL: Float
        var outR: Float
        fun nextStereoSample()
    }

    /**
     * Warm stereo dual-delay feedback reverb with low-pass damping in the feedback path.
     * Creates spacious studio ambience without metallic ringing.
     */
    private class WarmStereoReverb {
        private val bufL = FloatArray(13109) // ~297 ms
        private val bufR = FloatArray(17989) // ~408 ms
        private val bufCross = FloatArray(9719) // ~220 ms cross-reflection
        private var posL = 0
        private var posR = 0
        private var posC = 0
        private var lpL = 0f
        private var lpR = 0f
        private var lpC = 0f
        var outL = 0f
        var outR = 0f

        fun clear() {
            bufL.fill(0f)
            bufR.fill(0f)
            bufCross.fill(0f)
            lpL = 0f
            lpR = 0f
            lpC = 0f
            outL = 0f
            outR = 0f
        }

        fun process(inL: Float, inR: Float, wet: Float) {
            val dL = bufL[posL]
            val dR = bufR[posR]
            val dC = bufCross[posC]

            // Warm analog low-pass damping inside feedback loop
            lpL = lpL * 0.62f + dL * 0.38f
            lpR = lpR * 0.62f + dR * 0.38f
            lpC = lpC * 0.68f + dC * 0.32f

            bufL[posL] = inL + lpL * 0.42f + lpC * 0.16f
            bufR[posR] = inR + lpR * 0.42f - lpC * 0.16f
            bufCross[posC] = (inL + inR) * 0.5f + (lpL + lpR) * 0.22f

            if (++posL >= bufL.size) posL = 0
            if (++posR >= bufR.size) posR = 0
            if (++posC >= bufCross.size) posC = 0

            val dry = 1f - wet * 0.35f
            outL = inL * dry + (lpL * 0.72f + lpC * 0.28f) * wet
            outR = inR * dry + (lpR * 0.72f - lpC * 0.28f) * wet
        }
    }

    /**
     * Reusable polyphonic voice for soft felt piano / music box / chimes.
     */
    private class ToneVoice {
        var active = false
        var oscSin = 0.0
        var oscCos = 1.0
        var sinInc = 0.0
        var cosInc = 1.0
        var renormCounter = 0
        var ageSamples = 0
        var decayRate = 0.00004
        var attackSamples = 400
        var invAttackSamples = 1.0 / 400.0
        var decayMult = 1.0
        var brightMult = 1.0
        var decayEnv = 1.0
        var brightEnv = 1.0
        var velocity = 0.5f
        var panL = 0.707f
        var panR = 0.707f
        var h2Weight = 0.22
        var h3Weight = 0.06
        var h2DecayBoost = 2.4

        fun trigger(
            midi: Int,
            vel: Float,
            decaySeconds: Double,
            attackMs: Double,
            pan: Float,
            h2: Double,
            h3: Double,
            h2Boost: Double = 2.4
        ) {
            active = true
            val phaseInc = TWO_PI * midiToFreq(midi) / SAMPLE_RATE
            oscSin = 0.0
            oscCos = 1.0
            sinInc = sin(phaseInc)
            cosInc = cos(phaseInc)
            renormCounter = 0
            ageSamples = 0
            decayRate = 4.6 / (decaySeconds * SAMPLE_RATE)
            attackSamples = ((attackMs / 1000.0) * SAMPLE_RATE).toInt().coerceAtLeast(16)
            invAttackSamples = 1.0 / attackSamples.toDouble()
            h2DecayBoost = h2Boost
            decayMult = exp(-decayRate)
            brightMult = exp(-decayRate * h2DecayBoost)
            decayEnv = 1.0
            brightEnv = 1.0
            velocity = vel
            val angle = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25 * PI)
            panL = cos(angle).toFloat()
            panR = sin(angle).toFloat()
            h2Weight = h2
            h3Weight = h3
        }

        fun sample(): Float {
            if (!active) return 0f
            val env = if (ageSamples < attackSamples) {
                ageSamples * invAttackSamples
            } else {
                val cur = decayEnv
                decayEnv *= decayMult
                cur
            }
            if (env < 0.0004 && ageSamples > attackSamples) {
                active = false
                return 0f
            }
            val curBright = brightEnv
            brightEnv *= brightMult
            val s1 = oscSin
            val c1 = oscCos
            val s2 = 2.0 * s1 * c1
            val s3 = s1 * (3.0 - 4.0 * s1 * s1)
            val s = s1 +
                h2Weight * curBright * s2 +
                h3Weight * curBright * curBright * s3
            val nextSin = s1 * cosInc + c1 * sinInc
            val nextCos = c1 * cosInc - s1 * sinInc
            oscSin = nextSin
            oscCos = nextCos
            if (++renormCounter >= 256) {
                renormCounter = 0
                val inv = 1.5 - 0.5 * (oscSin * oscSin + oscCos * oscCos)
                oscSin *= inv
                oscCos *= inv
            }
            ageSamples++
            return (s * env * velocity).toFloat()
        }
    }

    /**
     * Track 1: 「星夜钢琴」 — Warm felt Rhodes / lo-fi piano arpeggios in C major 9 -> Am9 -> Fmaj7 -> G6
     * with a soft velvet warm pad cushion underneath.
     */
    private class StarryPianoSynthesizer : TrackSynthesizer {
        override val reverbWet = 0.52f
        override var outL = 0f
        override var outR = 0f

        private val voices = Array(10) { ToneVoice() }
        private var nextVoice = 0

        // 4 chords x 8 eighth-ish arpeggio steps = 32-step gentle melodic cycle (~27 seconds loop with expressive dynamics)
        private val melodySteps = intArrayOf(
            // Cmaj9 (C3, G3, B3, D4, E4, G4, D4, B3)
            48, 55, 59, 62, 64, 67, 62, 59,
            // Am9 (A2, E3, G3, B3, C4, E4, B3, G3)
            45, 52, 55, 59, 60, 64, 59, 55,
            // Fmaj7 (F2, C3, E3, A3, C4, E4, A3, G3)
            41, 48, 52, 57, 60, 64, 57, 55,
            // G6add9 (G2, D3, G3, A3, B3, D4, A3, G3)
            43, 50, 55, 57, 59, 62, 57, 55
        )
        private val chordPadRoots = intArrayOf(48, 45, 41, 43) // C3, A2, F2, G2
        private val chordPadFifths = intArrayOf(55, 52, 48, 50) // G3, E3, C3, D3
        private val chordPadRootFreqs = DoubleArray(chordPadRoots.size) { midiToFreq(chordPadRoots[it]) }
        private val chordPadFifthFreqs = DoubleArray(chordPadFifths.size) { midiToFreq(chordPadFifths[it]) }

        private var stepIndex = 0
        private var samplesUntilNextNote = 0
        private var padPhase1 = 0.0
        private var padPhase2 = 0.0
        private var padFreq1 = chordPadRootFreqs[0]
        private var padFreq2 = chordPadFifthFreqs[0]
        private var lfoPhase = 0.0
        private val stepBaseSamples = (SAMPLE_RATE * 0.86).toInt()

        override fun nextStereoSample() {
            if (samplesUntilNextNote <= 0) {
                val note = melodySteps[stepIndex]
                val bar = stepIndex / 8
                val beatInBar = stepIndex % 8
                val isRoot = beatInBar == 0
                val velocity = when {
                    isRoot -> 0.42f
                    beatInBar == 4 || beatInBar == 5 -> 0.36f
                    else -> 0.28f
                }
                val pan = ((note - 56).toFloat() / 18f).coerceIn(-0.65f, 0.65f)
                triggerVoice(
                    midi = note,
                    vel = velocity,
                    decaySec = if (isRoot) 4.4 else 3.1,
                    attackMs = 14.0,
                    pan = pan,
                    h2 = 0.24,
                    h3 = 0.06
                )
                // Occasional gentle high harmonic sparkle on step 4
                if (beatInBar == 4) {
                    val sparkle = when (bar) {
                        0 -> 76 // E5
                        1 -> 72 // C5
                        2 -> 72 // C5
                        else -> 74 // D5
                    }
                    triggerVoice(
                        midi = sparkle,
                        vel = 0.15f,
                        decaySec = 3.6,
                        attackMs = 22.0,
                        pan = -pan * 0.7f,
                        h2 = 0.14,
                        h3 = 0.02
                    )
                }

                stepIndex = (stepIndex + 1) % melodySteps.size
                // Subtle rubato breathing
                val rubato = if (beatInBar == 7) 1.24 else if (beatInBar == 3) 1.08 else 1.0
                samplesUntilNextNote = (stepBaseSamples * rubato).toInt()
            }
            samplesUntilNextNote--

            // Smoothly glide warm background pad to current chord
            val currentBar = ((stepIndex - 1 + melodySteps.size) % melodySteps.size) / 8
            val targetF1 = chordPadRootFreqs[currentBar]
            val targetF2 = chordPadFifthFreqs[currentBar]
            padFreq1 += (targetF1 - padFreq1) * 0.00018
            padFreq2 += (targetF2 - padFreq2) * 0.00018
            padPhase1 += TWO_PI * padFreq1 / SAMPLE_RATE
            if (padPhase1 >= TWO_PI) padPhase1 -= TWO_PI
            padPhase2 += TWO_PI * padFreq2 / SAMPLE_RATE
            if (padPhase2 >= TWO_PI) padPhase2 -= TWO_PI
            lfoPhase += TWO_PI * 0.11 / SAMPLE_RATE
            if (lfoPhase >= TWO_PI) lfoPhase -= TWO_PI

            val padBreath = (0.085 + 0.025 * sin(lfoPhase)).toFloat()
            val padSample = (sin(padPhase1) * 0.65 + sin(padPhase2) * 0.35).toFloat() * padBreath

            var sumL = padSample
            var sumR = padSample
            for (v in voices) {
                if (v.active) {
                    val s = v.sample()
                    sumL += s * v.panL
                    sumR += s * v.panR
                }
            }
            outL = sumL
            outR = sumR
        }

        private fun triggerVoice(
            midi: Int,
            vel: Float,
            decaySec: Double,
            attackMs: Double,
            pan: Float,
            h2: Double,
            h3: Double
        ) {
            voices[nextVoice].trigger(midi, vel, decaySec, attackMs, pan, h2, h3)
            nextVoice = (nextVoice + 1) % voices.size
        }
    }

    /**
     * Track 2: 「月光八音盒」 — Crystalline gentle celesta / music-box waltz in G major
     * with a soft dreamy chord bed.
     */
    private class MoonlightMusicBoxSynthesizer : TrackSynthesizer {
        override val reverbWet = 0.58f
        override var outL = 0f
        override var outR = 0f

        private val voices = Array(12) { ToneVoice() }
        private var nextVoice = 0

        // Gentle 3/4 lullaby motif in G Major (24 steps)
        private val melody = intArrayOf(
            // Gmaj7: B4, D5, G5, F#5, D5, B4
            71, 74, 79, 78, 74, 71,
            // Em7: G4, B4, E5, D5, B4, G4
            67, 71, 76, 74, 71, 67,
            // Cmaj9: E4, G4, D5, C5, B4, G4
            64, 67, 74, 72, 71, 67,
            // D6: F#4, A4, D5, B4, A4, F#4
            66, 69, 74, 71, 69, 66
        )
        private val bassNotes = intArrayOf(55, 52, 48, 50) // G3, E3, C3, D3
        private val bassFreqs = DoubleArray(bassNotes.size) { midiToFreq(bassNotes[it]) }

        private var step = 0
        private var countdown = 0
        private val stepSamples = (SAMPLE_RATE * 0.68).toInt()
        private var shimmerPhase = 0.0
        private var padPhase = 0.0
        private var padFreq = bassFreqs[0]

        override fun nextStereoSample() {
            if (countdown <= 0) {
                val bar = step / 6
                val posInBar = step % 6
                val note = melody[step]
                val pan = sin(step * 0.7).toFloat() * 0.55f

                // Crystal celesta pluck
                trigger(
                    midi = note,
                    vel = if (posInBar == 0 || posInBar == 3) 0.30f else 0.22f,
                    decaySec = 2.6,
                    attackMs = 4.5,
                    pan = pan,
                    h2 = 0.16,
                    h3 = 0.09,
                    h2Boost = 3.2
                )
                // Soft warm bass accompaniment on beat 1 of each 6-step waltz measure
                if (posInBar == 0) {
                    trigger(
                        midi = bassNotes[bar],
                        vel = 0.26f,
                        decaySec = 4.2,
                        attackMs = 28.0,
                        pan = 0f,
                        h2 = 0.12,
                        h3 = 0.01,
                        h2Boost = 2.0
                    )
                }

                step = (step + 1) % melody.size
                countdown = if (posInBar == 5) (stepSamples * 1.18).toInt() else stepSamples
            }
            countdown--

            val currentBar = ((step - 1 + melody.size) % melody.size) / 6
            val targetPad = bassFreqs[currentBar]
            padFreq += (targetPad - padFreq) * 0.00015
            padPhase += TWO_PI * padFreq / SAMPLE_RATE
            if (padPhase >= TWO_PI) padPhase -= TWO_PI
            shimmerPhase += TWO_PI * 0.16 / SAMPLE_RATE
            if (shimmerPhase >= TWO_PI) shimmerPhase -= TWO_PI

            val bed = (sin(padPhase) * (0.065 + 0.018 * sin(shimmerPhase))).toFloat()
            var l = bed
            var r = bed
            for (v in voices) {
                if (v.active) {
                    val s = v.sample()
                    l += s * v.panL
                    r += s * v.panR
                }
            }
            outL = l
            outR = r
        }

        private fun trigger(
            midi: Int,
            vel: Float,
            decaySec: Double,
            attackMs: Double,
            pan: Float,
            h2: Double,
            h3: Double,
            h2Boost: Double
        ) {
            voices[nextVoice].trigger(midi, vel, decaySec, attackMs, pan, h2, h3, h2Boost)
            nextVoice = (nextVoice + 1) % voices.size
        }
    }

    /**
     * Track 3: 「空谷颂钵」 — Tibetan singing-bowl harmonic drones + serene pentatonic chimes.
     */
    private class ZenSingingBowlSynthesizer : TrackSynthesizer {
        override val reverbWet = 0.62f
        override var outL = 0f
        override var outR = 0f

        private val voices = Array(8) { ToneVoice() }
        private var nextVoice = 0
        private val pentatonicNotes = intArrayOf(62, 64, 67, 69, 71, 74, 76, 79) // D major / B minor pentatonic

        private var p1L = 0.0; private var p1R = 0.0
        private var p2L = 0.0; private var p2R = 0.0
        private var p3 = 0.0
        private var breathPhase = 0.0
        private var chimeCountdown = SAMPLE_RATE // 1st chime after 1s
        private var chimeIdx = 0

        override fun nextStereoSample() {
            // Warm singing bowl drone: D3 (146.83 Hz) + A3 (220 Hz) + D4 (293.66 Hz) with gentle organic beating
            p1L = (p1L + TWO_PI * 146.83 / SAMPLE_RATE) % TWO_PI
            p1R = (p1R + TWO_PI * 147.28 / SAMPLE_RATE) % TWO_PI
            p2L = (p2L + TWO_PI * 220.00 / SAMPLE_RATE) % TWO_PI
            p2R = (p2R + TWO_PI * 220.42 / SAMPLE_RATE) % TWO_PI
            p3 = (p3 + TWO_PI * 293.66 / SAMPLE_RATE) % TWO_PI
            breathPhase = (breathPhase + TWO_PI * 0.09 / SAMPLE_RATE) % TWO_PI

            val breath = (0.72 + 0.28 * sin(breathPhase)).toFloat()
            val droneL = (sin(p1L) * 0.22 + sin(p2L) * 0.14 + sin(p3) * 0.07).toFloat() * breath
            val droneR = (sin(p1R) * 0.22 + sin(p2R) * 0.14 + sin(p3) * 0.07).toFloat() * breath

            if (chimeCountdown <= 0) {
                val note = pentatonicNotes[chimeIdx % pentatonicNotes.size]
                val pan = if (chimeIdx % 2 == 0) -0.5f else 0.5f
                voices[nextVoice].trigger(
                    midi = note,
                    vel = 0.22f,
                    decaySeconds = 5.4,
                    attackMs = 35.0,
                    pan = pan,
                    h2 = 0.18,
                    h3 = 0.04,
                    h2Boost = 1.6
                )
                nextVoice = (nextVoice + 1) % voices.size
                chimeIdx = (chimeIdx + 3) % pentatonicNotes.size
                chimeCountdown = (SAMPLE_RATE * (2.6 + (chimeIdx % 3) * 0.9)).toInt()
            }
            chimeCountdown--

            var l = droneL
            var r = droneR
            for (v in voices) {
                if (v.active) {
                    val s = v.sample()
                    l += s * v.panL
                    r += s * v.panR
                }
            }
            outL = l
            outR = r
        }
    }

    /**
     * Track 4: 「深夜细雨」 — Deeply low-pass filtered warm night rain (zero harsh static hiss!)
     * with soft stereo raindrop patters and cozy room warmth.
     */
    private class WarmNightRainSynthesizer : TrackSynthesizer {
        override val reverbWet = 0.34f
        override var outL = 0f
        override var outR = 0f

        private val rng = Random(4242)
        // Independent stereo 2-stage low-pass filters for lush warm rain texture
        private var brownL = 0.0; private var lp1L = 0.0; private var lp2L = 0.0
        private var brownR = 0.0; private var lp1R = 0.0; private var lp2R = 0.0
        private var swellPhase = 0.0

        // Gentle soft raindrop resonators
        private var dropEnvL = 0.0; private var dropPhaseL = 0.0; private var dropFreqL = 620.0
        private var dropEnvR = 0.0; private var dropPhaseR = 0.0; private var dropFreqR = 740.0
        private var nextDropL = 9000
        private var nextDropR = 17000

        override fun nextStereoSample() {
            swellPhase = (swellPhase + TWO_PI * 0.075 / SAMPLE_RATE) % TWO_PI
            val rainIntensity = 0.78 + 0.22 * sin(swellPhase)

            val wL = rng.nextDouble(-1.0, 1.0)
            val wR = rng.nextDouble(-1.0, 1.0)

            // Warm brown-tinted base + 2-stage soft low-pass (~1.1 kHz cutoff, zero radio-static harshness)
            brownL = (brownL + wL * 0.032) * 0.992
            lp1L = lp1L * 0.86 + wL * 0.14
            lp2L = lp2L * 0.82 + lp1L * 0.18

            brownR = (brownR + wR * 0.032) * 0.992
            lp1R = lp1R * 0.86 + wR * 0.14
            lp2R = lp2R * 0.82 + lp1R * 0.18

            // Gentle soft raindrops on window eaves
            if (--nextDropL <= 0) {
                dropEnvL = 0.055 + rng.nextDouble(0.0, 0.045)
                dropFreqL = 420.0 + rng.nextDouble(0.0, 380.0)
                dropPhaseL = 0.0
                nextDropL = (SAMPLE_RATE * (0.28 + rng.nextDouble(0.0, 0.75))).toInt()
            }
            if (--nextDropR <= 0) {
                dropEnvR = 0.055 + rng.nextDouble(0.0, 0.045)
                dropFreqR = 460.0 + rng.nextDouble(0.0, 420.0)
                dropPhaseR = 0.0
                nextDropR = (SAMPLE_RATE * (0.32 + rng.nextDouble(0.0, 0.82))).toInt()
            }

            var dropSampleL = 0.0
            if (dropEnvL > 0.0005) {
                dropPhaseL += TWO_PI * dropFreqL / SAMPLE_RATE
                dropSampleL = sin(dropPhaseL) * dropEnvL
                dropEnvL *= 0.9975
            }
            var dropSampleR = 0.0
            if (dropEnvR > 0.0005) {
                dropPhaseR += TWO_PI * dropFreqR / SAMPLE_RATE
                dropSampleR = sin(dropPhaseR) * dropEnvR
                dropEnvR *= 0.9975
            }

            outL = ((brownL * 0.55 + lp2L * 0.95) * rainIntensity + dropSampleL).toFloat()
            outR = ((brownR * 0.55 + lp2R * 0.95) * rainIntensity + dropSampleR).toFloat()
        }
    }

    /**
     * Track 5: 「潮汐海风」 — Slow rhythmic 9.5-second ocean swell with deeply filtered warm surf
     * and subtle stereo shoreline drift.
     */
    private class OceanTideSynthesizer : TrackSynthesizer {
        override val reverbWet = 0.40f
        override var outL = 0f
        override var outR = 0f

        private val rng = Random(8899)
        private var wavePhase = 0.0
        private var panPhase = 0.0
        private var lp1L = 0.0; private var lp2L = 0.0; private var deepL = 0.0
        private var lp1R = 0.0; private var lp2R = 0.0; private var deepR = 0.0
        private var warmDronePhase = 0.0

        override fun nextStereoSample() {
            // 9.5-second soothing ocean breathing cycle
            wavePhase = (wavePhase + TWO_PI / (9.5 * SAMPLE_RATE)) % TWO_PI
            panPhase = (panPhase + TWO_PI / (16.0 * SAMPLE_RATE)) % TWO_PI
            warmDronePhase = (warmDronePhase + TWO_PI * 65.41 / SAMPLE_RATE) % TWO_PI // Soft C2 horizon warmth

            // Smooth raised-cosine ocean swell envelope (0.18 at ebb -> 1.0 at gentle crest)
            val normWave = (1.0 - cos(wavePhase)) * 0.5
            val swell = 0.18 + 0.82 * normWave * normWave

            // Dynamic low-pass filter opens slightly at wave crest and softens at ebb
            val filterAlpha = 0.045 + 0.135 * normWave
            val wL = rng.nextDouble(-1.0, 1.0)
            val wR = rng.nextDouble(-1.0, 1.0)

            deepL = (deepL + wL * 0.025) * 0.995
            lp1L = lp1L * (1.0 - filterAlpha) + wL * filterAlpha
            lp2L = lp2L * 0.88 + lp1L * 0.12

            deepR = (deepR + wR * 0.025) * 0.995
            lp1R = lp1R * (1.0 - filterAlpha) + wR * filterAlpha
            lp2R = lp2R * 0.88 + lp1R * 0.12

            val stereoDrift = sin(panPhase) * 0.18
            val panL = 1.0 - stereoDrift
            val panR = 1.0 + stereoDrift
            val horizon = sin(warmDronePhase) * 0.032

            outL = (((deepL * 0.65 + lp2L * 1.15) * swell * panL) + horizon).toFloat()
            outR = (((deepR * 0.65 + lp2R * 1.15) * swell * panR) + horizon).toFloat()
        }
    }
}
