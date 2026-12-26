package com.keendult.pour.test.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 웹 앱의 선 아이콘(ICO)과 같은 그림 */
private const val STAR = "M12 4l2.5 5.1 5.6.8-4 4 .9 5.6-5-2.6-5 2.6.9-5.6-4-4 5.6-.8z"

object Ico {
    private fun line(name: String, d: String, w: Float = 2.1f, fill: Boolean = false) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                PathParser().parsePathString(d).toNodes(),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = if (fill) null else SolidColor(Color.Black),
                strokeLineWidth = w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    val scale = line("scale", "M5 5.5h14M12 5.5v2.5M6.8 8h10.4a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H6.8a3 3 0 0 1-3-3v-6a3 3 0 0 1 3-3zM8 16.5a4 4 0 0 1 8 0M12 16.5l2-2.4")
    /** 바늘만 따로 움직이려고 [scale]을 둘로 나눔. 바늘은 (12, 16.5)에서 돎 */
    val scaleBody = line("scaleBody", "M5 5.5h14M12 5.5v2.5M6.8 8h10.4a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H6.8a3 3 0 0 1-3-3v-6a3 3 0 0 1 3-3zM8 16.5a4 4 0 0 1 8 0")
    val needle = line("needle", "M12 16.5l2-2.4")
    val records = line("records", "M7.2 4.5h9.6a2.2 2.2 0 0 1 2.2 2.2v11.6a2.2 2.2 0 0 1-2.2 2.2H7.2A2.2 2.2 0 0 1 5 18.3V6.7a2.2 2.2 0 0 1 2.2-2.2zM9 3.5h6v2.4H9zM8.6 10.5h6.8M8.6 14h6.8M8.6 17.5h3.8")
    val tare = line("tare", "M3 12h5M16 12h5M6 9l-3 3 3 3M18 9l3 3-3 3M9.8 12a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0-4.4 0", 2f)
    val reset = line("reset", "M5 12a7 7 0 1 0 2.1-5M5 4.5V8h3.5", 2f)
    val back = line("back", "M14.5 5.5 8 12l6.5 6.5")
    val close = line("close", "M6.5 6.5l11 11M17.5 6.5l-11 11")
    val beans = ImageVector.Builder("beans", 24.dp, 24.dp, 24f, 24f).apply {
        addGroup(rotate = 38f, pivotX = 12f, pivotY = 12f)
        listOf("M5.8 12a6.2 9 0 1 0 12.4 0a6.2 9 0 1 0-12.4 0", "M12 3.4c-2.3 2.6-2.3 5.8 0 8.6s2.3 6 0 8.6").forEach {
            addPath(PathParser().parsePathString(it).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        clearGroup()
    }.build()
    val link = line("link", "M10 14a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-1 1M14 10a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l1-1")
    val cam = line("cam", "M4 8.6A1.6 1.6 0 0 1 5.6 7H8l1.5-2.2h5L16 7h2.4A1.6 1.6 0 0 1 20 8.6v9a1.6 1.6 0 0 1-1.6 1.6H5.6A1.6 1.6 0 0 1 4 17.6zM8.6 13a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0")
    val cal = line("cal", "M6 5.5h12a2 2 0 0 1 2 2V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7.5a2 2 0 0 1 2-2zM4 10h16M8.5 3.5v4M15.5 3.5v4")
    val snow = line("snow", "M12 3.5v17M4.6 7.75l14.8 8.5M4.6 16.25l14.8-8.5")
    val search = line("search", "M4.5 10.5a6 6 0 1 0 12 0a6 6 0 1 0-12 0M15 15l5 5")
    val gear = line("gear", "M12 8.8a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4M19.4 13.5a7.6 7.6 0 0 0 0-3l1.9-1.5-1.9-3.3-2.3.9a7.6 7.6 0 0 0-2.6-1.5L14.1 2.7h-4.2l-.4 2.4a7.6 7.6 0 0 0-2.6 1.5l-2.3-.9L2.7 9l1.9 1.5a7.6 7.6 0 0 0 0 3L2.7 15l1.9 3.3 2.3-.9a7.6 7.6 0 0 0 2.6 1.5l.4 2.4h4.2l.4-2.4a7.6 7.6 0 0 0 2.6-1.5l2.3.9 1.9-3.3z", 1.9f)
    val help = line("help", "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17M9.6 9.6a2.5 2.5 0 1 1 3.7 2.2c-.9.5-1.3 1-1.3 1.9M12 16.7v.1", 1.8f)
    val next = line("next", "M9.5 5.5 16 12l-6.5 6.5")
    val plus = line("plus", "M12 5v14M5 12h14")
    val minus = line("minus", "M5 12h14")
    val recipes = line("recipes", "M12 6.6C10.4 5.3 8.2 4.8 4 5v13c4.2-.2 6.4.3 8 1.6 1.6-1.3 3.8-1.8 8-1.6V5c-4.2-.2-6.4.3-8 1.6zM12 6.6V19.6")
    val shuffle = line("shuffle", "M3 7h3.5c2.2 0 3.6 1 4.8 3l1.4 4c1.2 2 2.6 3 4.8 3H21M3 17h3.5c1.6 0 2.8-.5 3.8-1.6M13.7 8.6c1-1.1 2.2-1.6 3.8-1.6H21M18 4l3 3-3 3M18 14l3 3-3 3")
    val check = line("check", "M5.5 12.5l4.5 4.5 8.5-10")
    val grind = line("grind", "M4.6 8.4a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0M14.6 11.4a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0-5.4 0M7.4 17.4a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0-4.8 0M16 18.2h.02M15.4 5.4h.02")
    val cup = line("cup", "M5 9.5h12v3.5a6 6 0 0 1-12 0zM17 10.5h1.6a2.4 2.4 0 0 1 0 4.8H16.4M8.5 3.8v2.6M11 3.2v3.2M13.5 3.8v2.6")
    val star = line("star", STAR, 1.8f)
    val starOn = line("starOn", STAR, fill = true)
    val down = line("down", "M6 9.5l6 6 6-6")
    val up = line("up", "M6 14.5l6-6 6 6")
    val play = line("play", "M8 5.5v13l10-6.5z", fill = true)
    val pause = line("pause", "M8.5 6.5v11M15.5 6.5v11", 3f)
    val more = line("more", "M12 5.5h.01M12 12h.01M12 18.5h.01", 3f)
    val tag = line("tag", "M4.5 5.5h8.5l6.5 6.5-6.5 6.5H4.5z")
    val gauge = line("gauge", "M4.2 17.6a9 9 0 1 1 15.6 0M13.3 12.3l2.9-3.4M12 11.8a2 2 0 1 0 0 4a2 2 0 1 0 0-4")
    val curves = line("curves", "M4 18.5c4 0 4.5-9 8.5-9s4 4 7.5 4M4 13.5c4 0 5-8 9-8s4 2.5 7 2.5")
    val people = line("people", "M6 9a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0-6.4 0M3.5 19c.4-3.4 2.6-5.2 5.7-5.2s5.3 1.8 5.7 5.2M15.5 6.2a3 3 0 0 1 0 5.7M17.2 14.4c1.9.8 3 2.3 3.3 4.6", 2f)
    val trophy = line("trophy", "M7 4h10v5a5 5 0 0 1-10 0zM7 6H4a3 3 0 0 0 3.4 4M17 6h3a3 3 0 0 1-3.4 4M12 14v4M8.5 20h7M10 18h4", 1.6f)
    /** 실력 단계: 씨앗 · 새싹 · 꽃 · 체리 · 생두 · 원두 */
    val levels = listOf(
        "M12 6c4 3 4 9 0 12c-4-3-4-9 0-12", "M12 20v-9M12 11c0-4 3-6 7-6c0 4-3 6-7 6M12 14c0-3-2-5-6-5c0 3 2 5 6 5",
        "M10 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M12 10c-3-6 3-6 0 0M14 12c6-3 6 3 0 0M12 14c3 6-3 6 0 0M10 12c-6 3-6-3 0 0",
        "M4 15a4 4 0 1 0 8 0a4 4 0 1 0-8 0M12 16a4 4 0 1 0 8 0a4 4 0 1 0-8 0M8 11c1-4 4-6 7-7c0 4 1 6 1 8",
        "M6 12a6 8 0 1 0 12 0a6 8 0 1 0-12 0M12 4v16", "M6 12a6 8 0 1 0 12 0a6 8 0 1 0-12 0M12 4c-3 5 3 11 0 16",
    ).mapIndexed { i, d -> line("level$i", d, 1.4f) }
    val pen = line("pen", "M4 20l1-4L16.5 4.5l3 3L8 19zM14 7l3 3", 1.9f)
    val receipt = line("receipt", "M6 3.5h12v17l-3-2-3 2-3-2-3 2zM9 8.5h6M9 12.5h6", 1.9f)
    val updown = line("updown", "M8 10l4-4 4 4M8 14l4 4 4-4")
    val key = line("key", "M14.5 9.5a4 4 0 1 1-3.2-3.9M11 12l8 8M16 17l2-2", 1.9f)
    val screen = line("screen", "M4 5h16v11H4zM9 20h6M12 16v4", 1.9f)
    val inbox = line("inbox", "M4 13h4l1.5 3h5L16 13h4M4 13l3-8h10l3 8v6H4z")
    val flag = line("flag", "M6 21V4.5M6 5h11.5l-2.8 4 2.8 4H6")
    val stop = line("stop", "M8.5 7h7A1.5 1.5 0 0 1 17 8.5v7a1.5 1.5 0 0 1-1.5 1.5h-7A1.5 1.5 0 0 1 7 15.5v-7A1.5 1.5 0 0 1 8.5 7z", fill = true)
}

@Composable
fun Glyph(v: ImageVector, label: String?, size: Dp = 24.dp, tint: Color = LocalContentColor.current) =
    Icon(v, label, Modifier.size(size), tint)
