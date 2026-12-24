package com.keendult.pour.wear

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** 진동만으로 알 수 있게 뜻마다 다르게: (시작, 길이, 세기 0~1) */
enum class Cue(vararg val beats: Triple<Int, Int, Float>) {
    /** 멈춰요 */ STOP(Triple(0, 520, 1f)),
    /** 다음 푸어 3·2·1초 전에 한 번씩 */ COUNT(Triple(0, 60, .5f)),
    /** 지금 부어요 */ GO(Triple(0, 160, 1f)),
    /** 넘었어요 */ OVER(Triple(0, 90, 1f), Triple(150, 90, 1f), Triple(300, 90, 1f)),
    /** 다 내려왔어요 */ DONE(Triple(0, 300, .8f), Triple(430, 300, .8f)),
    /** 저울이나 폰과 끊겼어요 */ LOST(Triple(0, 120, .4f), Triple(260, 120, .4f)),
    /** 연결됐어요 · 눌렀어요 */ TICK(Triple(0, 40, .7f));

    fun times() = buildList { var at = 0; beats.forEach { (a, d, _) -> add((a - at).toLong()); add(d.toLong()); at = a + d } }.toLongArray()
    fun amps() = beats.flatMap { listOf(0, (it.third * 255).toInt()) }.toIntArray()
}

class Buzz(ctx: Context) {
    private val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
    /** 시험에서 무엇이 울렸는지 봄 */
    val log = ArrayDeque<Cue>()
    operator fun invoke(c: Cue) {
        log.addLast(c); if (log.size > 60) log.removeFirst()
        val x = v?.takeIf { it.hasVibrator() } ?: return
        x.vibrate(if (x.hasAmplitudeControl()) VibrationEffect.createWaveform(c.times(), c.amps(), -1) else VibrationEffect.createWaveform(c.times(), -1))
    }
}
