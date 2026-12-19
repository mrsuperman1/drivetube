package com.mrphuc.drivetube.ui

import java.util.Locale

fun formatDuration(totalSec: Long): String {
    if (totalSec <= 0) return ""
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/** YouTube-VN style: "1,2 Tr lượt xem", "345 N lượt xem". */
fun formatViews(views: Long): String? {
    if (views < 0) return null
    fun short(v: Double) =
        if (v >= 10) v.toLong().toString()
        else String.format(Locale.US, "%.1f", v).removeSuffix(".0").replace('.', ',')
    val text = when {
        views >= 1_000_000_000 -> short(views / 1e9) + " T"
        views >= 1_000_000 -> short(views / 1e6) + " Tr"
        views >= 1_000 -> short(views / 1e3) + " N"
        else -> views.toString()
    }
    return "$text lượt xem"
}
