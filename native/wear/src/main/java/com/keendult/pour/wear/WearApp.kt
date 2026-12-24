package com.keendult.pour.wear

import android.app.Application
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.scale.ScaleLink

/** 더블블룸 워치 앱. 저울 연결 · 추출 안내 · 레시피 · 기록은 폰 앱과 같은 코드(core)를 씀 */
open class WearApp : Application() {
    val scale by lazy { ScaleLink(this) }
    val records by lazy { Records(this) }
    val book by lazy { Book(Book.library(this)) }
    val buzz by lazy { Buzz(this) }
    val phone by lazy { PhoneLink(this) }
    /** 지금 내리는 중인 것 (알림에 보일 말). null이면 알림 없음 */
    var now: String? = null
}
