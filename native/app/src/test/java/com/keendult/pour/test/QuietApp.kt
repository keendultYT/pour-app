package com.keendult.pour.test

import androidx.lifecycle.ViewModelProvider

/** 뷰모델 공장이 앞 시험의 앱을 쥐고 있지 않게: 시험마다 새 앱의 기록으로 시작 */
private fun forget() = ViewModelProvider.AndroidViewModelFactory::class.java.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == ViewModelProvider.AndroidViewModelFactory::class.java }.also { check(it.isNotEmpty()) }.forEach { it.isAccessible = true; it.set(null, null) }.also { freshFiles() }
/** 파일 나누기(FileProvider)가 앞 시험의 임시 폴더를 기억해서, 시험마다 비움 */
private fun freshFiles() { val m = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as java.util.HashMap<*, *>; synchronized(m) { m.clear() } }

/** 시험은 진짜 서버에 묻지 않음 */
private val NoNet = com.keendult.pour.test.data.Net { _, _, _ -> throw com.keendult.pour.test.data.NetError("시험") }

/** 화면 시험용: 첫 안내 없이 바로 앱 화면으로 */
open class QuietApp : PourApp() {
    /** 시험 환경에는 폰의 보안 저장소가 없어서 뒤집어 두기만 함 */
    override val locker get() = object : com.keendult.pour.test.ailink.Locker { override fun seal(b: ByteArray) = b.reversedArray(); override fun open(b: ByteArray) = b.reversedArray() }
    var pcPorts = 9 to 9; override fun pcPort(lm: Boolean) = if (lm) pcPorts.second else pcPorts.first
    var ai: String? = null; override fun aiBase(k: com.keendult.pour.test.ailink.AiKind) = ai ?: error("시험은 진짜 AI에 묻지 않음")
    /** 시험에는 구글 플레이 서비스가 없어서, 읽었다고 칠 글자를 넣어 둠. null이면 읽기 실패 */
    var seen: List<com.keendult.pour.test.data.Glimpse>? = null; var slow = 0L; override val eyes = object : com.keendult.pour.test.data.Eyes { override fun wake() {}; override suspend fun read(b: android.graphics.Bitmap) = kotlinx.coroutines.delay(slow).let { seen ?: error("시험") } }
    val wrist = FakeWatch(); override val air get() = wrist
    override val cheers get() = false; override suspend fun finisherOpen() = false
    companion object { var logo = false }; override val opens get() = logo
    override val greets get() = false; override fun onCreate() { forget(); super.onCreate(); net = NoNet } }
/** 처음 연 사람 */
class NewApp : PourApp() { override suspend fun finisherOpen() = false; override fun onCreate() { forget(); super.onCreate(); net = NoNet } }
