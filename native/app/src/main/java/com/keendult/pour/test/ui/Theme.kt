package com.keendult.pour.test.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import com.keendult.pour.test.R

/** 색은 pour-guide DESIGN.md '계측기' + '앱 화면 규칙' 글자색. 글자에 투명도를 주지 않음 (ColorTest) */
@Immutable
data class PourColors(
    val bg: Color, val card: Color, val line: Color, val txt: Color, val t2: Color, val sub: Color, /** 빈 입력 칸의 보기 글자에만 */ val ghost: Color, val well: Color,
    val acc: Color, val btn: Color, val btnInk: Color, val green: Color, val red: Color,
    val disc: Color, val ring: Color, val dialText: Color, val dialText2: Color, val dotOn: Color, val dotOff: Color,
    val dialLine: Color, val water: Color, val flow: Color, /** 컵 저울 · 커피액 */ val amber: Color,
)

internal val Dark = PourColors(
    bg = Color(0xFF0B0D10), card = Color(0xFF14181D), line = Color(0xFF222831), txt = Color(0xFFEEF1F5),
    t2 = Color(0xFFE6EAF0), sub = Color(0xFFC6CED9), ghost = Color(0xFF8A94A3), well = Color(0xFF1B2027),
    acc = Color(0xFFFF8A1F), btn = Color(0xFFFF8A1F), btnInk = Color(0xFF14171C), green = Color(0xFF34D399), red = Color(0xFFF87171),
    disc = Color(0xFF1B1D21), ring = Color(0x0DFFF4E4), dialText = Color(0xFFF2EFE9), dialText2 = Color(0xFFCFCBC4),
    dotOn = Color(0xFFF2EFE9), dotOff = Color(0x47F2EFE9), dialLine = Color(0x24FFF4E4), water = Color(0xFF5B9BFF), flow = Color(0xFF2DD4BF), amber = Color(0xFFF0B44A),
)

internal val Light = PourColors(
    bg = Color(0xFFF4F5F7), card = Color(0xFFFFFFFF), line = Color(0xFFD6DBE2), txt = Color(0xFF0A0C0F),
    t2 = Color(0xFF14181F), sub = Color(0xFF2B323C), ghost = Color(0xFF6B7380), well = Color(0xFFF3F4F6),
    acc = Color(0xFFC2560A), btn = Color(0xFFFF8A1F), btnInk = Color(0xFF14171C), green = Color(0xFF047857), red = Color(0xFFDC2626),
    disc = Color(0xFFF8F7F5), ring = Color(0x0A1E1914), dialText = Color(0xFF0A0C0F), dialText2 = Color(0xFF2B2823),
    dotOn = Color(0xFF16140F), dotOff = Color(0x4D16140F), dialLine = Color(0x1F1E1914), water = Color(0xFF2563EB), flow = Color(0xFF0F766E), amber = Color(0xFF9A5B00),
)

val LocalPour = staticCompositionLocalOf { Dark }
val pour: PourColors @Composable get() = LocalPour.current

@OptIn(ExperimentalTextApi::class)
private fun face(w: Int) = Font(R.font.pretendard, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Pretendard = FontFamily(face(400), face(500), face(600), face(700))

/** 숫자 폭이 같아 값이 바뀌어도 흔들리지 않음 */
const val TNUM = "tnum"

@Composable
fun PourTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    val base: ColorScheme = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.btn, onPrimary = c.btnInk, background = c.bg, onBackground = c.txt, surface = c.bg, onSurface = c.txt,
        onSurfaceVariant = c.sub, surfaceContainer = c.bg, surfaceContainerHigh = c.card, surfaceContainerLow = c.card,
        surfaceVariant = c.well, outline = c.line, outlineVariant = c.line,
        secondaryContainer = c.acc.copy(alpha = .14f), onSecondaryContainer = c.acc, error = c.red,
    )
    val t = Typography()
    fun TextStyle.p(w: FontWeight = FontWeight.Medium) = copy(fontFamily = Pretendard, fontWeight = w, letterSpacing = TextStyle.Default.letterSpacing, lineBreak = LineBreak.Heading)
    val typo = Typography(
        titleLarge = t.titleLarge.p(FontWeight.SemiBold), titleMedium = t.titleMedium.p(FontWeight.SemiBold), titleSmall = t.titleSmall.p(FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.p(), bodyMedium = t.bodyMedium.p(), bodySmall = t.bodySmall.p(),
        labelLarge = t.labelLarge.p(FontWeight.SemiBold), labelMedium = t.labelMedium.p(), labelSmall = t.labelSmall.p(),
        displayLarge = t.displayLarge.p(FontWeight.SemiBold), displayMedium = t.displayMedium.p(FontWeight.SemiBold), displaySmall = t.displaySmall.p(FontWeight.SemiBold),
        headlineLarge = t.headlineLarge.p(FontWeight.SemiBold), headlineMedium = t.headlineMedium.p(FontWeight.SemiBold), headlineSmall = t.headlineSmall.p(FontWeight.SemiBold),
    )
    CompositionLocalProvider(LocalPour provides c) { MaterialTheme(colorScheme = scheme, typography = typo, content = content) }
}
