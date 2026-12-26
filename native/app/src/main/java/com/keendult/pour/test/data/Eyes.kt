package com.keendult.pour.test.data

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 사진에서 글자 읽기. 사진은 폰 밖으로 나가지 않음 */
interface Eyes { /** 글자 읽기를 미리 준비 */ fun wake(); suspend fun read(b: Bitmap): List<Glimpse> }

/** 구글 플레이 서비스의 한국어 글자 인식(ML Kit). 처음 한 번 플레이 서비스가 인식 자료를 받아 둠 */
class PlayEyes(private val ctx: Context) : Eyes {
    private val eye by lazy { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }
    override fun wake() { try { ModuleInstall.getClient(ctx).installModules(ModuleInstallRequest.newBuilder().addApi(eye).build()) } catch (_: Exception) {} }
    override suspend fun read(b: Bitmap): List<Glimpse> = eye.process(InputImage.fromBitmap(b, 0)).await().textBlocks.flatMap { it.lines }.mapNotNull { l -> l.boundingBox?.let { Glimpse(l.text, it.left.toFloat(), it.top.toFloat(), it.height().toFloat(), it.width().toFloat()) } }
    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c -> addOnSuccessListener { c.resume(it) }; addOnFailureListener { c.resumeWithException(it) }; addOnCanceledListener { c.cancel() } }
}
