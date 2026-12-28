package com.keendult.pour.test.ui

import android.content.ActivityNotFoundException
import androidx.activity.result.ActivityResultLauncher

/** 파일이나 앨범을 고르는 화면이 없는 기기도 있음. 그때 앱이 꺼지지 않고 [fail]로 알림 */
fun <I> ActivityResultLauncher<I>.open(i: I, fail: () -> Unit) = try { launch(i) } catch (_: ActivityNotFoundException) { fail() }
const val NO_FILES = "이 기기에서 파일 고르는 화면을 열지 못했어요"
const val NO_ALBUM = "앨범을 열지 못했어요"
