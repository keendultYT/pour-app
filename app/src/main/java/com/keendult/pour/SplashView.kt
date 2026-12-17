package com.keendult.pour

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 0.12 앱 시작 화면: 웹 3.50 시작 애니메이션과 같은 그림 (주황 원 아이콘 → 점 링 72개가 차오르며 0.0→15.0 g → POUR).
 * 앱이 켜지자마자 웹 화면 위를 덮고, 페이지가 다 뜨면(done) 사라짐 → 그동안의 검은 화면이 안 보임.
 * 애니메이션은 하루 한 번(prefs spl_day), 다른 때는 아이콘만 보이다가 페이지가 뜨면 사라짐.
 * 웹의 시작 로고는 설치 앱(display-mode standalone)일 때만 떠서 이 앱 안에서는 안 뜸 → 겹치지 않음.
 */
class SplashView(ctx: Context, private val onGone: () -> Unit) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val icon: Drawable? = try { ctx.getDrawable(R.drawable.ic_launcher_foreground) } catch (_: Exception) { null }
    private val light = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO
    private val bg = if (light) Color.parseColor("#F3F4F6") else Color.parseColor("#0B0D10")
    private val disc = if (light) Color.WHITE else Color.parseColor("#14171B")
    private val fg = if (light) Color.parseColor("#0A0C0F") else Color.parseColor("#EEF1F5")
    private val acc = Color.parseColor("#FF8A1F")
    private val anim: Boolean
    private var start = 0L
    private var loaded = false
    private var fadeAt = 0L
    private var gone = false

    init {
        val prefs = ctx.getSharedPreferences("pour", Context.MODE_PRIVATE)
        val c = Calendar.getInstance()
        val day = "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH) + 1}-${c.get(Calendar.DAY_OF_MONTH)}"
        val still = try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } catch (_: Exception) { false }
        anim = !still && prefs.getString("spl_day", "") != day
        if (anim) prefs.edit().putString("spl_day", day).apply()
        setBackgroundColor(bg)
        isClickable = true
        postDelayed({ done() }, 9000)   // 안전 종료: 페이지가 안 떠도 9초 뒤엔 걷어냄
    }

    /** 페이지가 다 떴을 때 (MainActivity onPageFinished) */
    fun done() { if (!loaded) { loaded = true; invalidate() } }

    override fun onTouchEvent(e: MotionEvent): Boolean {   // 누르면 애니메이션 건너뜀 (페이지가 떴을 때만 바로 걷힘)
        if (e.action == MotionEvent.ACTION_UP) { start = System.nanoTime() - 1_700_000_000L; invalidate() }
        return true
    }

    private fun l01(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

    override fun onDraw(c: Canvas) {
        if (gone) return
        val now = System.nanoTime()
        if (start == 0L) start = now
        val t = if (anim) (now - start) / 1e6f else 0f          // ms
        val animDone = !anim || t >= 1650f
        if (loaded && animDone && fadeAt == 0L) fadeAt = now
        val fo = if (fadeAt == 0L) 1f else 1f - ((now - fadeAt) / 1e6f / 300f).coerceIn(0f, 1f)
        if (fo <= 0f) { gone = true; onGone(); return }
        alpha = fo

        val cx = width / 2f; val cy = height / 2f
        val dp = resources.displayMetrics.density
        val m = min(width, height) / dp
        val dIcon = min(176f, m * 0.44f) * dp                  // 웹과 같은 크기 (아이콘 지름 · 링 상자)
        val u = min(300f, m * 0.72f) * dp / 200f

        // 1) 아이콘: 처음 0.3초 → 작아지며 사라짐 (애니메이션 없으면 계속)
        val iconA = if (!anim) 1f else 1f - l01(t, 300f, 550f)
        if (iconA > 0f) {
            val sc = if (!anim) 1f else 1f - 0.2f * l01(t, 300f, 550f)
            val r = dIcon * sc / 2f
            c.save(); clip.reset(); clip.addCircle(cx, cy, r, Path.Direction.CW); c.clipPath(clip)
            p.style = Paint.Style.FILL; p.color = acc; p.alpha = (255 * iconA).toInt()
            c.drawCircle(cx, cy, r, p); p.alpha = 255
            icon?.let { ic ->   // 앞그림은 가운데 0.8로 줄여 둔 것 → 1.25배로 그려 원에 맞춤
                val h = r * 1.25f
                ic.setBounds((cx - h).toInt(), (cy - h).toInt(), (cx + h).toInt(), (cy + h).toInt())
                ic.alpha = (255 * iconA).toInt(); ic.draw(c); ic.alpha = 255
            }
            c.restore()
        }

        // 2) 점 링 + 숫자 (0.3초부터, 끝나면 POUR가 남은 채로 페이지를 기다림)
        if (anim) {
            val ra = l01(t, 300f, 550f)
            if (ra > 0f) {
                p.style = Paint.Style.FILL; p.color = disc; p.alpha = (255 * ra).toInt()
                c.drawCircle(cx, cy, 66f * u, p)
                val x = l01(t, 350f, 1250f)
                val e = 1f - (1f - x) * (1f - x) * (1f - x)
                val n = 72; val k = (e * n).toInt()
                for (i in 0 until n) {
                    val a = (-Math.PI / 2 + i * 2 * Math.PI / n).toFloat()
                    p.color = fg; p.alpha = ((if (i < k) 255f else 41f) * ra).toInt()
                    c.drawCircle(cx + 84f * u * cos(a), cy + 84f * u * sin(a), 2.2f * u, p)
                }
                val la = (-Math.PI / 2 + e * 2 * Math.PI).toFloat()
                p.color = acc; p.alpha = (255 * ra).toInt()
                c.drawCircle(cx + 84f * u * cos(la), cy + 84f * u * sin(la), 4.6f * u, p)
                p.textAlign = Paint.Align.CENTER; p.color = fg; p.alpha = (255 * ra).toInt()
                if (t < 1300f) {
                    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); p.textSize = 36f * u; p.letterSpacing = 0f
                    c.drawText(String.format(java.util.Locale.US, "%.1f", 15f * e), cx, cy + 10f * u, p)
                    p.typeface = Typeface.DEFAULT; p.textSize = 11f * u; p.alpha = (153 * ra).toInt()
                    c.drawText("g", cx, cy + 31f * u, p)
                } else {
                    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); p.textSize = 30f * u; p.letterSpacing = 0.13f
                    c.drawText("POUR", cx, cy + 11f * u, p); p.letterSpacing = 0f
                }
                p.alpha = 255
            }
        }
        if (anim && !animDone || fadeAt != 0L) postInvalidateOnAnimation()
    }
}
