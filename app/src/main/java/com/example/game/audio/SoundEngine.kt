package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.engine.AudioCue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset procedural PCM audio synthesizer:
 * - Real-time continuous engine & drift tire-screech AudioTrack
 * - Pre-synthesized low-latency one-shot combat & UI sound effects
 */
class SoundEngine {
    private val sampleRate = 22050
    private val executor = Executors.newCachedThreadPool()
    private val running = AtomicBoolean(false)

    @Volatile var sfxVolume = 0.85f
    @Volatile var musicVolume = 0.45f
    @Volatile var muted = false

    @Volatile private var engineSpeedNorm = 0f
    @Volatile private var engineBoosting = false
    @Volatile private var engineDrifting = false
    @Volatile private var engineActive = false

    private val cachedPcm = HashMap<AudioCue, ShortArray>()

    init {
        executor.execute {
            cachedPcm[AudioCue.MACHINE_GUN] = synthGunshot()
            cachedPcm[AudioCue.ROCKET] = synthRocket()
            cachedPcm[AudioCue.ENERGY] = synthEnergy()
            cachedPcm[AudioCue.EXPLOSION] = synthExplosion()
            cachedPcm[AudioCue.HIT_METAL] = synthMetalHit()
            cachedPcm[AudioCue.COLLISION] = synthCollision()
            cachedPcm[AudioCue.POWERUP] = synthPowerUp()
            cachedPcm[AudioCue.MINE_DROP] = synthMineDrop()
            cachedPcm[AudioCue.UI_CLICK] = synthClick()
            cachedPcm[AudioCue.RELOAD] = synthReload()
            cachedPcm[AudioCue.VICTORY] = synthFanfare(true)
            cachedPcm[AudioCue.DEFEAT] = synthFanfare(false)
            cachedPcm[AudioCue.BOOST_START] = synthRocket()
        }
    }

    fun startEngineLoop() {
        if (running.getAndSet(true)) return
        executor.execute {
            val bufSize = AudioTrack.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                running.set(false)
                return@execute
            }

            val chunk = ShortArray(512)
            var phase1 = 0.0
            var phase2 = 0.0
            var phase3 = 0.0
            var ambPhase = 0.0
            var lpNoise = 0.0
            val rng = Random(5)

            try {
                track.play()
                while (running.get()) {
                    val mVol = if (muted) 0f else sfxVolume
                    val ambVol = if (muted) 0f else musicVolume
                    val spd = engineSpeedNorm.coerceIn(0f, 1.4f)
                    val boost = engineBoosting
                    val drift = engineDrifting
                    val active = engineActive

                    val baseHz = 44.0 + spd * 110.0 + (if (boost) 36.0 else 0.0)
                    val d1 = baseHz * 2.0 * PI / sampleRate
                    val d2 = baseHz * 2.01 * 2.0 * PI / sampleRate
                    val d3 = 315.0 * 2.0 * PI / sampleRate
                    val dAmb = 55.0 * 2.0 * PI / sampleRate

                    for (i in chunk.indices) {
                        var s = 0.0
                        if (active && mVol > 0.01f) {
                            // Saw-harmonic V8 rumble
                            val eng = sin(phase1) * 0.45 + sin(phase1 * 2.0) * 0.28 + sin(phase2 * 0.5) * 0.25
                            val growl = (eng * (1.0 + sin(phase1 * 0.25) * 0.25)).coerceIn(-1.0, 1.0)
                            s += growl * (0.14 + spd * 0.14) * mVol
                            // Boost turbine whine
                            if (boost) {
                                s += sin(phase3 * 3.1) * 0.09 * mVol
                            }
                            // Tire screech bandpass noise while drifting
                            if (drift) {
                                val n = rng.nextDouble(-1.0, 1.0)
                                lpNoise = lpNoise * 0.8 + n * 0.2
                                s += (sin(phase3 * 4.3 + lpNoise * 2.5) * 0.12 + lpNoise * 0.10) * mVol
                            }
                        }
                        // Subtle moody dark industrial bass drone
                        if (ambVol > 0.01f) {
                            val drone = sin(ambPhase) * 0.55 + sin(ambPhase * 1.498) * 0.25
                            val lfo = 0.65 + 0.35 * sin(ambPhase * 0.008)
                            s += drone * 0.06 * lfo * ambVol
                        }
                        phase1 += d1; phase2 += d2; phase3 += d3; ambPhase += dAmb
                        chunk[i] = (s.coerceIn(-0.98, 0.98) * 32767.0).toInt().toShort()
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Throwable) {
            } finally {
                try { track.stop(); track.release() } catch (_: Throwable) {}
            }
        }
    }

    fun updateEngine(speedNorm: Float, boosting: Boolean, drifting: Boolean, active: Boolean) {
        engineSpeedNorm = speedNorm
        engineBoosting = boosting
        engineDrifting = drifting
        engineActive = active
    }

    fun play(cue: AudioCue, gain: Float = 1f) {
        if (muted || sfxVolume < 0.02f) return
        val pcm = cachedPcm[cue] ?: return
        val vol = (sfxVolume * gain).coerceIn(0f, 1f)
        executor.execute {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes((pcm.size * 2).coerceAtLeast(1024))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(vol)
                track.play()
                Thread.sleep((pcm.size * 1000L / sampleRate) + 40L)
                track.stop()
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
        running.set(false)
        executor.shutdownNow()
    }

    private fun synthGunshot(): ShortArray {
        val len = (sampleRate * 0.095).toInt()
        val out = ShortArray(len)
        val rng = Random(1)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 42.0)
            val punch = sin(2.0 * PI * (240.0 * exp(-t * 25.0)) * t)
            val noise = rng.nextDouble(-1.0, 1.0)
            out[i] = ((punch * 0.45 + noise * 0.65) * env * 0.8 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthRocket(): ShortArray {
        val len = (sampleRate * 0.36).toInt()
        val out = ShortArray(len)
        val rng = Random(2)
        var lp = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 5.2) * (1.0 - exp(-t * 60.0))
            val n = rng.nextDouble(-1.0, 1.0)
            lp = lp * 0.72 + n * 0.28
            val tone = sin(2.0 * PI * (120.0 + t * 180.0) * t) * 0.25
            out[i] = ((lp * 1.15 + tone) * env * 0.9 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthEnergy(): ShortArray {
        val len = (sampleRate * 0.28).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 9.5)
            val freq = 980.0 * exp(-t * 6.5) + 140.0
            val s = sin(2.0 * PI * freq * t) * 0.65 + sin(4.0 * PI * freq * t) * 0.25
            out[i] = (s * env * 0.78 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthExplosion(): ShortArray {
        val len = (sampleRate * 0.85).toInt()
        val out = ShortArray(len)
        val rng = Random(3)
        var lp = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 3.4)
            val n = rng.nextDouble(-1.0, 1.0)
            lp = lp * 0.86 + n * 0.14
            val sub = sin(2.0 * PI * (68.0 * exp(-t * 3.0) + 28.0) * t)
            out[i] = ((sub * 0.62 + lp * 1.25 + n * exp(-t * 14.0) * 0.35) * env * 0.95 * 32767)
                .toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthMetalHit(): ShortArray {
        val len = (sampleRate * 0.14).toInt()
        val out = ShortArray(len)
        val rng = Random(4)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 26.0)
            val ring = sin(2.0 * PI * 1420.0 * t) * 0.45 + sin(2.0 * PI * 2180.0 * t) * 0.3
            val spark = rng.nextDouble(-1.0, 1.0) * exp(-t * 48.0) * 0.45
            out[i] = ((ring + spark) * env * 0.68 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthCollision(): ShortArray {
        val len = (sampleRate * 0.24).toInt()
        val out = ShortArray(len)
        val rng = Random(6)
        var lp = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 12.0)
            lp = lp * 0.8 + rng.nextDouble(-1.0, 1.0) * 0.2
            val thud = sin(2.0 * PI * (95.0 * exp(-t * 10.0) + 32.0) * t)
            out[i] = ((thud * 0.7 + lp * 0.5) * env * 0.85 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthPowerUp(): ShortArray {
        val len = (sampleRate * 0.32).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 5.0)
            val freq = when {
                t < 0.09 -> 523.25
                t < 0.18 -> 659.25
                else -> 783.99
            }
            val s = sin(2.0 * PI * freq * t) * 0.7
            out[i] = (s * env * 0.6 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthMineDrop(): ShortArray {
        val len = (sampleRate * 0.18).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 14.0)
            val s = sin(2.0 * PI * 860.0 * t)
            out[i] = (s * env * 0.5 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthClick(): ShortArray {
        val len = (sampleRate * 0.045).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 80.0)
            val s = sin(2.0 * PI * 1120.0 * t)
            out[i] = (s * env * 0.4 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthReload(): ShortArray {
        val len = (sampleRate * 0.22).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val click = if (t < 0.04 || (t > 0.12 && t < 0.16)) 1.0 else 0.0
            val s = sin(2.0 * PI * (if (t < 0.1) 420.0 else 680.0) * t) * click
            out[i] = (s * 0.55 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthFanfare(win: Boolean): ShortArray {
        val len = (sampleRate * 0.72).toInt()
        val out = ShortArray(len)
        val notes = if (win) doubleArrayOf(392.0, 523.25, 659.25, 783.99) else doubleArrayOf(311.13, 277.18, 246.94, 196.0)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val idx = (t / 0.18).toInt().coerceIn(0, 3)
            val localT = t - idx * 0.18
            val env = exp(-localT * 6.0)
            val s = sin(2.0 * PI * notes[idx] * t) * 0.55 + sin(4.0 * PI * notes[idx] * t) * 0.2
            out[i] = (s * env * 0.65 * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }
}
