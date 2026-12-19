package com.mrphuc.drivetube.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** YouTube links shared into the app ("Chia sẻ → DriveTube"), waiting for the UI. */
object IncomingLinks {
    private val _link = MutableStateFlow<String?>(null)
    val link: StateFlow<String?> = _link

    fun offer(link: String) { _link.value = link }
    fun consume() { _link.value = null }
}
