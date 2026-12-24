package com.keendult.pour.test

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** 음 하나: 시각(초) · 5음계의 자리 · 크기 · 길이배 */
class Tap(val at: Double, val key: Int, val vol: Double, val long: Double)

/** 앱에서 나는 소리. [main] = '중요한 것만'에서도 남 (시안 mock/motion의 나무 소리) */
enum class Cue(val main: Boolean, vararg val taps: Tap) {
    HIT(true, Tap(.0, 2, .5, 1.0), Tap(.09, 5, .55, 1.3)),
    COMBO(true, Tap(.0, 2, .45, 1.0), Tap(.09, 5, .5, 1.0), Tap(.18, 7, .55, 1.5)),
    OVER(true, Tap(.0, -8, .6, .5), Tap(.16, -9, .6, .6)),
    TICK(true, Tap(.0, 0, .35, .35)), GO(true, Tap(.0, 5, .55, 1.2)),
    END(true, Tap(.0, 5, .35, 1.0), Tap(.14, 2, .35, 1.0), Tap(.3, 0, .4, 1.8)),
    UP(true, *Array(9) { Tap(it * .075, it - 4, .1 + .015 * it, .4) }, Tap(.85, 0, .4, 1.8), Tap(.92, 2, .4, 1.8), Tap(.99, 3, .4, 1.8), Tap(1.08, 5, .5, 2.2), Tap(1.42, 7, .3, 1.6), Tap(1.6, 10, .26, 1.8)),
    WIN(true, Tap(.0, 0, .45, .6), Tap(.13, 0, .35, .5), Tap(.26, 2, .45, .7), Tap(.42, 5, .55, 2.4), Tap(.42, 3, .35, 2.4), Tap(.42, -5, .45, 2.4), Tap(.8, 7, .3, 1.4), Tap(.95, 10, .28, 2.0)),
    ALL(true, Tap(.0, -10, .55, 2.4), Tap(.05, -5, .45, 2.4), Tap(.12, 0, .4, 2.4), Tap(.2, 2, .36, 2.4), Tap(.3, 5, .4, 2.6), Tap(.75, 7, .25, 1.5), Tap(.95, 8, .22, 1.5), Tap(1.15, 10, .26, 2.2)),
    TARE(false, Tap(.0, 2, .2, .5), Tap(.08, 0, .18, .5)),
    GRAPH(false, *Array(14) { Tap(it * .042, (it * 10 / 13) - 1, .11, .4) }),
    BAR(false, Tap(.0, 1, .16, .5), Tap(.13, 2, .16, .5), Tap(.26, 3, .16, .5)),
    ROW(false, Tap(.0, -5, .22, .6), Tap(.2, -3, .22, .6), Tap(.4, -2, .22, .6), Tap(.6, -1, .22, .6), Tap(.97, 3, .5, 1.3)),
    FILL(false, *Array(10) { Tap(it * .2, it - 3, .24, .6) }),
    FIRST(false, Tap(.0, 3, .2, .5), Tap(.1, 7, .3, 1.0)),
    LAP(false, *Array(12) { Tap(.03 + it * .099, it - 3, .2, .6) }),
    /** 붓는 동안 목표에 가까울수록 높아지는 한 음. 재생 빠르기로 높이를 바꿔 씀 */
    DROP(false, Tap(.0, 0, .2, .6)),
}

/** 나무를 두드리는 소리를 코드로 만들어 냄. 폰이 무음이나 진동이면 안 남 */
object Sounds {
    const val OFF = 0; const val MAIN = 1; const val ALL = 2
    val LEVELS = listOf(OFF to "끄기", MAIN to "중요한 것만", ALL to "모두")
    var level by mutableIntStateOf(MAIN); private set
    /** 시험용: 낸 소리 이름 */
    val played = ArrayList<String>()

    private const val RATE = 44_100
    private const val MADE = "wood1"
    private var app: Context? = null
    private var pool: SoundPool? = null
    private val ids = HashMap<Cue, Int>()
    private val loaded = HashSet<Int>()

    private fun prefs(c: Context) = c.getSharedPreferences("looks", 0)
    /** 앱을 열 때. 소리 파일은 처음 한 번만 만듦 */
    fun load(c: Context, real: Boolean = true) { level = prefs(c).getInt("sound", MAIN); app = c.applicationContext.takeIf { real }; if (level != OFF) ready() }
    fun set(c: Context, v: Int) { level = v; prefs(c).edit { putInt("sound", v) }; if (v != OFF) ready() }

    private fun ready() {
        val c = app ?: return; if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        pool = p; p.setOnLoadCompleteListener { _, id, st -> if (st == 0) synchronized(loaded) { loaded += id } }
        kotlin.concurrent.thread(name = "sounds", priority = Thread.MIN_PRIORITY) {
            try {
                val dir = File(c.cacheDir, "sounds").apply { mkdirs() }
                for (q in Cue.entries) {
                    val f = File(dir, "$MADE-${q.name}.wav")
                    if (!f.exists()) { val t = File(dir, "${q.name}.tmp"); t.writeBytes(wav(render(q))); t.renameTo(f) }
                    val id = p.load(f.path, 1); synchronized(ids) { ids[q] = id }
                }
            } catch (_: java.io.IOException) { }   // 자리가 없으면 소리 없이
        }
    }

    fun play(q: Cue, speed: Float = 1f) {
        if (level == OFF || level == MAIN && !q.main) return
        synchronized(played) { played += q.name; if (played.size > 200) played.removeAt(0) }
        val c = app ?: return
        if ((c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val id = synchronized(ids) { ids[q] } ?: return
        if (synchronized(loaded) { id in loaded }) pool?.play(id, 1f, 1f, if (q.main) 2 else 1, 0, speed)
    }
    /** 붓는 동안의 한 음. [k] = 5음계의 자리 (-3..4) */
    fun drop(k: Int) = play(Cue.DROP, (hz(k) / hz(0)).toFloat().coerceIn(.5f, 2f))

    private val PEN = intArrayOf(0, 2, 4, 7, 9)
    fun hz(k: Int) = 523.25 * 2.0.pow((PEN[Math.floorMod(k, 5)] + 12 * Math.floorDiv(k, 5)) / 12.0)

    fun render(q: Cue): FloatArray {
        val n = ((q.taps.maxOf { it.at + .42 * it.long } + .6) * RATE).toInt(); val dry = FloatArray(n)
        fun tone(at: Double, f: Double, v: Double, d: Double) {
            if (f > RATE * .45) return
            val from = (at * RATE).toInt(); val len = min(n - from, (d * RATE).toInt()); val up = (.006 * RATE).toInt()
            for (i in 0 until len) {
                val e = if (i < up) 1e-4 * (v / 1e-4).pow(i.toDouble() / up) else v * (1e-4 / v).pow((i - up).toDouble() / (len - up))
                dry[from + i] += (e * sin(2 * PI * f * i / RATE)).toFloat()
            }
        }
        for (t in q.taps) { val f = hz(t.key); tone(t.at, f, t.vol * .9, .42 * t.long); tone(t.at, f * 3.93, t.vol * .24, .09); tone(t.at, f * 9.2, t.vol * .08, .03) }
        // 작은 방의 울림: 되돌아오는 소리 넷을 겹치고 둘로 흩뜨림
        val wet = FloatArray(n)
        for ((d, g) in listOf(1557 to .72f, 1617 to .71f, 1491 to .73f, 1422 to .74f)) { val b = FloatArray(n); var lp = 0f; for (i in 0 until n) { val back = if (i >= d) b[i - d] else 0f; lp += (back - lp) * .55f; b[i] = dry[i] + lp * g; wet[i] += back * .25f } }
        for (d in listOf(225, 556)) { val b = FloatArray(n); for (i in 0 until n) { val x = wet[i]; val back = if (i >= d) b[i - d] else 0f; b[i] = x + back * .5f; wet[i] = back - x * .5f } }
        val tail = (.05 * RATE).toInt()
        return FloatArray(n) { i -> val x = .62f * dry[i] + .16f * wet[i]; val s = if (abs(x) < .6f) x else (if (x > 0) 1 else -1) * (.6f + .35f * tanh((abs(x) - .6f) / .35f)); s * min(1f, max(0, n - 1 - i).toFloat() / tail) }
    }
    fun wav(s: FloatArray): ByteArray = ByteBuffer.allocate(44 + s.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(36 + s.size * 2); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(s.size * 2); s.forEach { putShort((it.coerceIn(-1f, 1f) * 32767).toInt().toShort()) }
    }.array()
}
