package com.keendult.pour.test

import com.keendult.pour.test.data.BETA
import com.keendult.pour.test.data.pageOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 앱 이름표와 커뮤니티가 짝이 맞는지: 플레이 앱만 공식, 시험 앱은 늘 베타. `-Pplay`를 붙여서도 돌림 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class ServerTest {
    @Test fun nameAndServerMatch() {
        val play = RuntimeEnvironment.getApplication().packageName == "com.keendult.pour"
        assertEquals(!play, BETA)
        assertEquals(if (play) "https://pour.keendult.com/r/a1" else "https://beta.keendult.com/r/a1", pageOf("a1", BETA))
    }
}
