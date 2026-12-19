package com.pdb.drivetube.playback

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.util.Log
import com.pdb.drivetube.data.EqPreset
import com.pdb.drivetube.data.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The sound settings, applied to the player's audio session: an [Equalizer] for the EQ
 * presets and, on Android 9+, a [DynamicsProcessing] compressor + limiter that evens out
 * loud and quiet songs. Effects are optional: a device that refuses one just plays plain.
 */
class AudioFx(private val context: Context, scope: CoroutineScope) {

    private var sessionId = 0
    private var eq: Equalizer? = null
    private var dynamics: DynamicsProcessing? = null

    init {
        scope.launch {
            combine(Library.eqPreset, Library.normalize) { p, n -> p to n }
                .collect { (preset, normalize) -> apply(preset, normalize) }
        }
    }

    /** The player got (or changed) its audio session: move the effects onto it. */
    fun attach(audioSessionId: Int) {
        if (audioSessionId == sessionId || audioSessionId <= 0) return
        release()
        sessionId = audioSessionId
        current = audioSessionId
        // Lets the phone's own sound effects (Samsung Dolby Atmos / SoundAlive) know about it.
        context.sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        )
        apply(Library.eqPreset.value, Library.normalize.value)
    }

    fun release() {
        if (sessionId > 0) {
            context.sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
                    .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            )
        }
        eq?.release(); eq = null
        dynamics?.release(); dynamics = null
        sessionId = 0
    }

    private fun apply(preset: EqPreset, normalize: Boolean) {
        if (sessionId <= 0) return
        applyEq(preset)
        applyDynamics(normalize)
    }

    private fun applyEq(preset: EqPreset) {
        if (preset == EqPreset.OFF) {
            eq?.release(); eq = null
            return
        }
        try {
            val e = eq ?: Equalizer(0, sessionId).also { eq = it }
            val (min, max) = e.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
            for (band in 0 until e.numberOfBands) {
                val hz = e.getCenterFreq(band.toShort()) / 1000 // milliHz → Hz
                val mB = (preset.gainDb(hz) * 100).toInt().coerceIn(min, max)
                e.setBandLevel(band.toShort(), mB.toShort())
            }
            e.enabled = true
        } catch (t: Throwable) {
            Log.w(TAG, "Equalizer unavailable", t)
            eq?.release(); eq = null
        }
    }

    private fun applyDynamics(on: Boolean) {
        if (!on || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            dynamics?.release(); dynamics = null
            return
        }
        if (dynamics != null) return
        try {
            // One full-band compressor (gentle 3:1 above -24 dB, slow release so it doesn't
            // pump), make-up gain to bring quiet songs up, then a limiter so nothing clips.
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2, // channels
                false, 0, // pre-EQ
                true, 1,  // multi-band compressor, one band
                false, 0, // post-EQ
                true,     // limiter
            ).build()
            val band = DynamicsProcessing.MbcBand(
                true, 20_000f, // whole spectrum
                10f, 400f,     // attack, release (ms)
                3f, -24f,      // ratio, threshold (dB)
                6f, -90f, 1f,  // knee, noise gate threshold, expander ratio
                0f, 7f,        // pre-gain, post-gain (dB)
            )
            val limiter = DynamicsProcessing.Limiter(
                true, true, 0,
                1f, 60f,   // attack, release (ms)
                10f, -1f,  // ratio, threshold (dB)
                0f,        // post-gain
            )
            val dp = DynamicsProcessing(0, sessionId, config)
            for (ch in 0 until 2) {
                dp.setMbcBandByChannelIndex(ch, 0, band)
                dp.setLimiterByChannelIndex(ch, limiter)
            }
            dp.enabled = true
            dynamics = dp
        } catch (t: Throwable) {
            Log.w(TAG, "DynamicsProcessing unavailable", t)
            dynamics?.release(); dynamics = null
        }
    }

    companion object {
        private const val TAG = "AudioFx"

        /** The live player's audio session, for opening the phone's own equalizer. */
        @Volatile
        var current = 0
            private set
    }
}
