package com.pdb.drivetube.playback

import android.view.Surface

/**
 * The screens that want to show the video right now: the phone's player screen and the
 * Android Auto video screen. The player has one video output, so the newest screen gets
 * it; when that one goes away, the previous one gets it back.
 *
 * While no screen wants video, the player turns its video track off (audio only), so
 * nothing is downloaded or decoded for a picture nobody sees. Main thread only.
 */
object VideoOutputs {
    private val outputs = mutableListOf<Pair<Any, Surface>>()

    /** Set by [PlaybackService]: called with the surface to render to, or null for none. */
    var sink: ((Surface?) -> Unit)? = null
        set(value) {
            field = value
            value?.invoke(current())
        }

    fun current(): Surface? = outputs.lastOrNull()?.second

    /** [owner] shows the video on [surface] (and takes it from any other screen). */
    fun show(owner: Any, surface: Surface) {
        if (outputs.lastOrNull()?.let { it.first === owner && it.second === surface } == true) return
        outputs.removeAll { it.first === owner }
        outputs += owner to surface
        sink?.invoke(surface)
    }

    /**
     * [owner] no longer shows the video. Returns once the player has let go of its surface,
     * so the caller may release that surface right after.
     */
    fun hide(owner: Any) {
        val wasCurrent = outputs.lastOrNull()?.first === owner
        if (!outputs.removeAll { it.first === owner }) return
        if (wasCurrent) sink?.invoke(current())
    }
}
