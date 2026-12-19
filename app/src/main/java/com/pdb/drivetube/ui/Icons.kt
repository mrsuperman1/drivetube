package com.pdb.drivetube.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

/** Small line-icon set drawn as vectors (no material-icons dependency, no emoji glyphs). */
object Ic {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"

    private fun line(name: String, vararg d: String) = build(name, filled = false, d)
    private fun solid(name: String, vararg d: String) = build(name, filled = true, d)

    private fun build(name: String, filled: Boolean, d: Array<out String>) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            d.forEach {
                addPath(
                    addPathNodes(it),
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = if (filled) null else SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Search = line("search", circle(11f, 11f, 7f), "M20 20l-3.5-3.5")
    val Mic = line("mic", "M9 6a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0z", "M5 11a7 7 0 0 0 14 0M12 18v3")
    val Close = line("close", "M6 6l12 12M18 6L6 18")
    val FillIn = line("fill_in", "M17 17L7 7M7 15V7h8")
    val Library = line("library", "M4 6h16M4 12h10M4 18h7", circle(17f, 18f, 2.5f), "M19.5 18V10")
    val Clock = line("clock", circle(12f, 12f, 8f), "M12 8v4l2.5 2.5")
    val Tune = line("tune", "M4 7h9M19 7h1M4 17h3M13 17h7", circle(16f, 7f, 2.5f), circle(10f, 17f, 2.5f))
    val ChevronDown = line("chevron_down", "M6 9l6 6 6-6")
    val ChevronRight = line("chevron_right", "M9 6l6 6-6 6")
    val Back = line("back", "M15 6l-6 6 6 6")
    val Plus = line("plus", "M12 5v14M5 12h14")
    val Note = line("note", "M9 18V6l11-2v12", circle(6f, 18f, 3f), circle(17f, 16f, 3f))
    val Video = line(
        "video",
        "M5 5h9a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "M16 10l5-3v10l-5-3z",
    )
    val Import = line("import", "M12 4v11m0 0l-4-4m4 4l4-4M5 20h14")
    val Shuffle = line("shuffle", "M16 4h4v4M4 20L20 4M20 16v4h-4M15 15l5 5M4 4l5 5")
    val Refresh = line("refresh", "M20 11a8 8 0 1 0-2.3 5.7M20 5v6h-6")
    val Trash = line("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val Check = line("check", "M5 12l5 5L20 7")

    val Play = solid("play", "M8 5.2v13.6a1 1 0 0 0 1.5.9l10.8-6.8a1 1 0 0 0 0-1.7L9.5 4.3A1 1 0 0 0 8 5.2z")
    val Pause = solid(
        "pause",
        "M7 5h2a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z",
        "M15 5h2a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z",
    )
    val Prev = solid(
        "prev", "M5 5h2.4v14H5z",
        "M19 5.5v13a.8.8 0 0 1-1.2.7L8.6 12.7a.8.8 0 0 1 0-1.4l9.2-6.5a.8.8 0 0 1 1.2.7z",
    )
    val Next = solid(
        "next", "M16.6 5H19v14h-2.4z",
        "M5 5.5v13a.8.8 0 0 0 1.2.7l9.2-6.5a.8.8 0 0 0 0-1.4L6.2 4.8A.8.8 0 0 0 5 5.5z",
    )
    val Bars = solid("bars", "M3 8h4v12H3z", "M10 4h4v16h-4z", "M17 10h4v10h-4z")
}

@Composable
fun Glyph(
    icon: ImageVector,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null,
) {
    Icon(icon, contentDescription, Modifier.size(size), tint = tint)
}
